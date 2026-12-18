import ast
import builtins
import codeop
import cProfile
import ctypes
import importlib
import json
import keyword
import os
import pkgutil
import pstats
import queue
import shlex
import shutil
import sys
import threading
import time
import tokenize
import traceback
import tracemalloc
import types
from io import StringIO


def _raise_async_exception(thread_ident, exception_cls=KeyboardInterrupt):
    """
    Raises an asynchronous exception in the target thread.
    This causes CPython to interrupt execution on the next bytecode instruction.
    """
    if not thread_ident:
        return False
    try:
        res = ctypes.pythonapi.PyThreadState_SetAsyncExc(
            ctypes.c_ulong(thread_ident),
            ctypes.py_object(exception_cls)
        )
        if res == 0:
            return False
        elif res > 1:
            ctypes.pythonapi.PyThreadState_SetAsyncExc(ctypes.c_ulong(thread_ident), None)
            return False
        return True
    except Exception:
        return False


class LiveTerminalWriter:
    def __init__(self, session, max_output_chars=500000):
        self.session = session
        self.max_output_chars = max(16384, int(max_output_chars or 500000))
        self._chars_written = 0
        self._truncated_notified = False
        self._line_counter = 0

    def write(self, text):
        if self.session.is_cancelled:
            raise KeyboardInterrupt("Execution cancelled")

        if not text:
            return

        text_str = str(text)

        if self._chars_written >= self.max_output_chars:
            if not self._truncated_notified:
                self._truncated_notified = True
                notice = "\n[Output truncated to protect device memory]\n"
                cb = self.session.callback
                if cb is not None and not self.session.is_cancelled:
                    try:
                        cb.write(notice)
                    except Exception:
                        pass
            return

        remaining = self.max_output_chars - self._chars_written
        if len(text_str) > remaining:
            text_str = text_str[:remaining]

        self._chars_written += len(text_str)

        try:
            self.session.output_buffer.write(text_str)
        except Exception:
            pass

        cb = self.session.callback
        if cb is not None and not self.session.is_cancelled:
            try:
                cb.write(text_str)
            except Exception:
                pass

        if self.session.is_cancelled:
            raise KeyboardInterrupt("Execution cancelled")

        if "\n" in text_str:
            self._line_counter += 1
            if self._line_counter % 30 == 0:
                time.sleep(0.0001)

    def flush(self):
        try:
            self.session.output_buffer.flush()
        except Exception:
            pass


class ExecutionSession:
    def __init__(self, session_id, code, callback=None, max_output_chars=500000, entry_file=None):
        self.session_id = str(session_id)
        self.code = code
        self.callback = callback
        self.namespace = {
            "__builtins__": __builtins__,
            "__name__": "__main__",
            "__doc__": None,
            "__package__": None,
            "__file__": entry_file or "<string>",
        }
        self.output_buffer = StringIO()
        self.input_queue = queue.Queue()
        self.waiting_for_input = False
        self.is_cancelled = False
        self.is_complete = False
        self.status = "IDLE"
        self.worker_thread = None
        self.thread_ident = None
        self.bytecode = None
        self.syntax_error = None
        self.writer = LiveTerminalWriter(self, max_output_chars=max_output_chars)
        self._lock = threading.RLock()

        try:
            self.bytecode = compile(code, entry_file or "<string>", "exec")
        except SyntaxError:
            self.syntax_error = traceback.format_exc()
        except Exception:
            self.syntax_error = traceback.format_exc()

    def cancel(self):
        with self._lock:
            if self.is_cancelled:
                return
            self.is_cancelled = True
            self.waiting_for_input = False
            self.status = "CANCELLED"
            self.callback = None
            try:
                self.input_queue.put_nowait("")
            except Exception:
                pass
            if self.thread_ident and self.worker_thread and self.worker_thread.is_alive():
                _raise_async_exception(self.thread_ident, KeyboardInterrupt)


_active_sessions = {}
_thread_to_session = {}
_registry_lock = threading.RLock()
_current_active_session_id = None
_last_variables_lock = threading.RLock()
_last_variables_json = "[]"
_session_variables_cache = {}


def register_session(session):
    global _current_active_session_id
    with _registry_lock:
        _active_sessions[session.session_id] = session
        _current_active_session_id = session.session_id


def unregister_session(session_id):
    global _current_active_session_id
    with _registry_lock:
        session = _active_sessions.pop(str(session_id), None)
        if session and session.thread_ident in _thread_to_session:
            _thread_to_session.pop(session.thread_ident, None)
        if _current_active_session_id == str(session_id):
            _current_active_session_id = None


def get_session_by_id(session_id):
    with _registry_lock:
        return _active_sessions.get(str(session_id))


def get_session_for_current_thread():
    tid = threading.current_thread().ident
    with _registry_lock:
        sess_id = _thread_to_session.get(tid)
        if sess_id:
            return _active_sessions.get(sess_id)
        if _current_active_session_id:
            return _active_sessions.get(_current_active_session_id)
        return None


class MultiplexedStream:
    def __init__(self, default_stream):
        self.default_stream = default_stream

    def write(self, text):
        session = get_session_for_current_thread()
        if session is not None:
            if session.is_cancelled:
                raise KeyboardInterrupt("Execution cancelled")
            session.writer.write(text)
        elif self.default_stream is not None:
            self.default_stream.write(text)

    def flush(self):
        session = get_session_for_current_thread()
        if session is not None:
            session.writer.flush()
        elif self.default_stream is not None:
            self.default_stream.flush()


_original_stdout = sys.stdout
_original_stderr = sys.stderr
sys.stdout = MultiplexedStream(_original_stdout)
sys.stderr = MultiplexedStream(_original_stderr)


def custom_input(prompt=""):
    session = get_session_for_current_thread()
    if session is None or session.is_cancelled:
        raise KeyboardInterrupt("Execution cancelled")

    if prompt:
        print(prompt, end="", flush=True)

    try:
        return str(session.input_queue.get_nowait())
    except queue.Empty:
        pass

    session.waiting_for_input = True

    cb = session.callback
    if cb is not None and hasattr(cb, "onWaitingForInput"):
        try:
            cb.onWaitingForInput(str(prompt))
        except Exception:
            pass

    while session.waiting_for_input and not session.is_cancelled:
        try:
            user_val = session.input_queue.get(timeout=0.2)
            session.waiting_for_input = False
            return str(user_val)
        except queue.Empty:
            continue

    if session.is_cancelled:
        raise KeyboardInterrupt("Execution cancelled")

    return ""


builtins.input = custom_input


def reset_interpreter():
    cancel_execution()
    with _registry_lock:
        _active_sessions.clear()
        _thread_to_session.clear()
        global _current_active_session_id
        _current_active_session_id = None


def cancel_execution(session_id=None):
    with _registry_lock:
        if session_id:
            session = _active_sessions.get(str(session_id))
            if session:
                session.cancel()
        else:
            for s in list(_active_sessions.values()):
                s.cancel()


def _evict_workspace_modules(abs_ws):
    if not abs_ws:
        return
    for mod_name in list(sys.modules.keys()):
        mod = sys.modules.get(mod_name)
        mod_file = getattr(mod, "__file__", None)
        if mod_file:
            try:
                if os.path.abspath(mod_file).startswith(abs_ws + os.sep):
                    sys.modules.pop(mod_name, None)
            except Exception:
                pass
    pycache_dir = os.path.join(abs_ws, "__pycache__")
    if os.path.isdir(pycache_dir):
        shutil.rmtree(pycache_dir, ignore_errors=True)
    importlib.invalidate_caches()


def _capture_namespace_variables(namespace):
    entries = []
    try:
        for key, val in namespace.items():
            if not isinstance(key, str) or (key.startswith("__") and key.endswith("__")):
                continue
            if isinstance(val, types.ModuleType):
                continue
            type_name = type(val).__name__
            if callable(val) and type_name in ("function", "type", "builtin_function_or_method"):
                continue

            length_val = None
            if isinstance(val, (str, bytes, list, tuple, dict, set, frozenset)):
                try:
                    length_val = len(val)
                except Exception:
                    length_val = None

            try:
                raw_repr = repr(val)
            except Exception as ex:
                raw_repr = f"<repr error: {type(ex).__name__}>"

            if len(raw_repr) > 120:
                preview = raw_repr[:117] + "..."
            else:
                preview = raw_repr

            entries.append({
                "name": key,
                "type": type_name,
                "preview": preview,
                "length": length_val,
            })
            if len(entries) >= 60:
                break
        entries.sort(key=lambda e: e["name"].lower())
    except Exception:
        pass
    return json.dumps(entries)


def get_last_variables(session_id=None):
    with _last_variables_lock:
        if session_id and str(session_id) in _session_variables_cache:
            return _session_variables_cache[str(session_id)]
        return _last_variables_json


def get_runtime_version():
    return f"Python {sys.version_info.major}.{sys.version_info.minor}.{sys.version_info.micro}"


def execute_statement(
    code,
    callback=None,
    timeout=300,
    max_output_chars=500000,
    session_id=None,
    workspace_dir=None,
    entry_filename=None,
    script_args=None,
    profile=False,
):
    global _last_variables_json
    if not code or code.isspace():
        return ["", "idle"]

    cancel_execution()

    if session_id is None:
        session_id = f"sess_{int(time.time() * 1000)}"
    else:
        session_id = str(session_id)

    with _last_variables_lock:
        _last_variables_json = "[]"
        if len(_session_variables_cache) > 16:
            _session_variables_cache.clear()
        _session_variables_cache[session_id] = "[]"

    abs_ws = os.path.abspath(workspace_dir) if workspace_dir and os.path.isdir(workspace_dir) else None
    entry_path = os.path.join(abs_ws, entry_filename or "main.py") if abs_ws else (entry_filename or "<string>")

    parsed_args = []
    if isinstance(script_args, (list, tuple)):
        parsed_args = [str(a) for a in script_args]
    elif isinstance(script_args, str) and script_args.strip():
        try:
            parsed_args = shlex.split(script_args)
        except Exception:
            parsed_args = script_args.strip().split()

    session = ExecutionSession(
        session_id,
        code,
        callback,
        max_output_chars=max_output_chars,
        entry_file=entry_path,
    )
    register_session(session)
    session.status = "RUNNING"

    if session.syntax_error:
        err = session.syntax_error
        session.status = "FAILED"
        if callback is not None:
            try:
                callback.write(err + "\n")
            except Exception:
                pass
        unregister_session(session.session_id)
        return [err, "error"]

    execution_result = [None, None]
    do_profile = bool(profile)

    def _run():
        global _last_variables_json
        tid = threading.current_thread().ident
        session.thread_ident = tid
        with _registry_lock:
            _thread_to_session[tid] = session.session_id

        added_sys_path = False
        old_argv = list(sys.argv)
        sys.argv = [entry_path] + parsed_args

        prof = None
        started_tm = False
        prof_start_ns = 0

        if abs_ws:
            _evict_workspace_modules(abs_ws)
            if abs_ws not in sys.path:
                sys.path.insert(0, abs_ws)
                added_sys_path = True

        try:
            if session.is_cancelled:
                raise KeyboardInterrupt("Execution cancelled before start")

            if do_profile:
                try:
                    if not tracemalloc.is_tracing():
                        tracemalloc.start()
                        started_tm = True
                    prof = cProfile.Profile()
                    prof_start_ns = time.perf_counter_ns()
                    prof.enable()
                except Exception:
                    prof = None

            exec(session.bytecode, session.namespace)

            if do_profile and prof is not None:
                try:
                    prof.disable()
                    elapsed_ms = (time.perf_counter_ns() - prof_start_ns) / 1_000_000.0
                    cur_mem, peak_mem = (0, 0)
                    if tracemalloc.is_tracing():
                        cur_mem, peak_mem = tracemalloc.get_traced_memory()
                    stats_stream = StringIO()
                    stats = pstats.Stats(prof, stream=stats_stream)
                    stats.sort_stats("cumtime")
                    stats.print_stats(6)
                    peak_kb = peak_mem / 1024.0
                    cur_kb = cur_mem / 1024.0
                    report = (
                        f"\n--- [Profiler] Time: {elapsed_ms:.2f} ms | "
                        f"Peak Mem: {peak_kb:.1f} KB | Current Mem: {cur_kb:.1f} KB ---\n"
                        + stats_stream.getvalue()
                    )
                    session.writer.write(report)
                except Exception:
                    pass

            session.status = "COMPLETED"
            execution_result[0] = session.output_buffer.getvalue()
            execution_result[1] = "completed"
            session.is_complete = True
        except KeyboardInterrupt:
            session.status = "CANCELLED"
            msg = "\n[Execution cancelled]\n"
            session.writer.write(msg)
            execution_result[0] = session.output_buffer.getvalue()
            execution_result[1] = "cancelled"
            session.is_complete = True
        except SystemExit as e:
            code_val = e.code if e.code is not None else 0
            if code_val != 0:
                msg = f"\n[Process exited with code {code_val}]\n"
                session.writer.write(msg)
                session.status = "FAILED"
                execution_result[1] = "error"
            else:
                session.status = "COMPLETED"
                execution_result[1] = "completed"
            execution_result[0] = session.output_buffer.getvalue()
            session.is_complete = True
        except BaseException:
            session.status = "FAILED"
            error_lines = traceback.format_exception(*sys.exc_info())
            clean_error = "".join(error_lines)
            session.writer.write(clean_error)
            execution_result[0] = session.output_buffer.getvalue()
            execution_result[1] = "error"
            session.is_complete = True
        finally:
            if prof is not None:
                try:
                    prof.disable()
                except Exception:
                    pass
            if started_tm and tracemalloc.is_tracing():
                try:
                    tracemalloc.stop()
                except Exception:
                    pass
            try:
                snap_json = _capture_namespace_variables(session.namespace)
                with _last_variables_lock:
                    _last_variables_json = snap_json
                    _session_variables_cache[session.session_id] = snap_json
            except Exception:
                pass
            sys.argv = old_argv
            if abs_ws:
                _evict_workspace_modules(abs_ws)
                if added_sys_path and abs_ws in sys.path:
                    try:
                        sys.path.remove(abs_ws)
                    except ValueError:
                        pass
            with _registry_lock:
                _thread_to_session.pop(tid, None)

    thread = threading.Thread(target=_run, name=f"PyLiveWorker-{session.session_id}", daemon=True)
    session.worker_thread = thread
    thread.start()
    thread.join(timeout=timeout)

    if thread.is_alive():
        timeout_msg = f"\n\n[TIMEOUT: Execution exceeded {timeout}s]\n"
        session.writer.write(timeout_msg)
        session.status = "TIMEOUT"
        session.cancel()
        unregister_session(session.session_id)
        return [session.output_buffer.getvalue(), "timeout"]

    unregister_session(session.session_id)
    return [
        execution_result[0] or "",
        execution_result[1] or ("cancelled" if session.is_cancelled else "completed")
    ]


def provide_input(user_input, session_id=None):
    with _registry_lock:
        if session_id:
            session = _active_sessions.get(str(session_id))
        else:
            session = _active_sessions.get(_current_active_session_id)

    if session is not None and not session.is_cancelled:
        session.waiting_for_input = False
        try:
            session.input_queue.put(str(user_input))
        except Exception:
            pass


def reset_waiting(session_id=None):
    with _registry_lock:
        if session_id:
            session = _active_sessions.get(str(session_id))
        else:
            session = _active_sessions.get(_current_active_session_id)

    if session is not None:
        session.waiting_for_input = False


def get_waiting_status(session_id=None):
    with _registry_lock:
        if session_id:
            session = _active_sessions.get(str(session_id))
        else:
            session = _active_sessions.get(_current_active_session_id)

    if session is None or session.is_cancelled:
        return "ready"
    return "waiting" if session.waiting_for_input else "ready"


# ==========================================================
# Offline AST Analyzer, PEP-8 Formatter, REPL & Completions
# ==========================================================

def _has_loop_exit(body):
    for node in ast.walk(ast.Module(body=body, type_ignores=[])):
        if isinstance(node, (ast.Break, ast.Return, ast.Raise, ast.Yield, ast.YieldFrom)):
            return True
        if isinstance(node, ast.Call):
            if isinstance(node.func, ast.Name) and node.func.id in ("exit", "quit"):
                return True
            if isinstance(node.func, ast.Attribute) and node.func.attr == "exit":
                return True
    return False


def analyze_code(source):
    diagnostics = []
    symbols = []
    if not source or not source.strip():
        return json.dumps({"diagnostics": diagnostics, "symbols": symbols})

    try:
        tree = ast.parse(source)
    except SyntaxError as e:
        line = max(1, e.lineno or 1)
        col = max(1, e.offset or 1)
        diagnostics.append({
            "line": line,
            "col": col,
            "endCol": max(col + 1, getattr(e, "end_offset", None) or (col + 1)),
            "severity": "error",
            "code": "E001",
            "message": f"{type(e).__name__}: {e.msg}",
        })
        return json.dumps({"diagnostics": diagnostics, "symbols": symbols})
    except Exception as e:
        diagnostics.append({
            "line": 1,
            "col": 1,
            "endCol": 2,
            "severity": "error",
            "code": "E000",
            "message": str(e),
        })
        return json.dumps({"diagnostics": diagnostics, "symbols": symbols})

    # Symbols outline (classes, methods, functions, module constants)
    for node in tree.body:
        if isinstance(node, ast.ClassDef):
            symbols.append({"name": node.name, "kind": "class", "line": node.lineno})
            for item in node.body:
                if isinstance(item, (ast.FunctionDef, ast.AsyncFunctionDef)):
                    symbols.append({
                        "name": f"{node.name}.{item.name}",
                        "kind": "method",
                        "line": item.lineno,
                    })
        elif isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            symbols.append({"name": node.name, "kind": "function", "line": node.lineno})
        elif isinstance(node, ast.Assign):
            for target in node.targets:
                if isinstance(target, ast.Name) and target.id.isupper():
                    symbols.append({"name": target.id, "kind": "constant", "line": node.lineno})

    # Used names across AST
    used_names = set()
    for node in ast.walk(tree):
        if isinstance(node, ast.Name) and isinstance(node.ctx, ast.Load):
            used_names.add(node.id)

    imported_bindings = []
    for node in tree.body:
        if isinstance(node, ast.Import):
            for alias in node.names:
                bound = alias.asname or alias.name.split(".")[0]
                imported_bindings.append((bound, node.lineno, node.col_offset + 1))
        elif isinstance(node, ast.ImportFrom):
            for alias in node.names:
                if alias.name == "*":
                    continue
                bound = alias.asname or alias.name
                imported_bindings.append((bound, node.lineno, node.col_offset + 1))

    for name, ln, col in imported_bindings:
        if not name.startswith("_") and name not in used_names:
            diagnostics.append({
                "line": ln,
                "col": col,
                "endCol": col + len(name),
                "severity": "warning",
                "code": "W001",
                "message": f"Unused import '{name}'",
            })

    _SHADOWED_BUILTINS = {
        "list", "dict", "set", "tuple", "str", "int", "float", "bool",
        "len", "sum", "min", "max", "id", "input", "print", "open", "type", "range"
    }

    def _check_unreachable(stmt_list):
        if not isinstance(stmt_list, list):
            return
        terminated = False
        for stmt in stmt_list:
            if terminated:
                diagnostics.append({
                    "line": stmt.lineno,
                    "col": stmt.col_offset + 1,
                    "endCol": stmt.col_offset + 8,
                    "severity": "warning",
                    "code": "W005",
                    "message": "Unreachable code after return/raise/break/continue",
                })
                break
            if isinstance(stmt, (ast.Return, ast.Raise, ast.Break, ast.Continue)):
                terminated = True

    for node in ast.walk(tree):
        if isinstance(node, ast.ExceptHandler) and node.type is None:
            diagnostics.append({
                "line": node.lineno,
                "col": node.col_offset + 1,
                "endCol": node.col_offset + 7,
                "severity": "warning",
                "code": "W002",
                "message": "Bare 'except:' catches system exits; specify 'except Exception:'",
            })
        elif isinstance(node, ast.While):
            is_const_true = isinstance(node.test, ast.Constant) and node.test.value is True
            if is_const_true and not _has_loop_exit(node.body):
                diagnostics.append({
                    "line": node.lineno,
                    "col": node.col_offset + 1,
                    "endCol": node.col_offset + 6,
                    "severity": "warning",
                    "code": "W003",
                    "message": "'while True:' has no 'break', 'return', or 'raise' exit",
                })
        elif isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
            all_defaults = list(node.args.defaults) + [d for d in node.args.kw_defaults if d is not None]
            for dflt in all_defaults:
                is_mutable_lit = isinstance(dflt, (ast.List, ast.Dict, ast.Set))
                is_mutable_call = (
                    isinstance(dflt, ast.Call)
                    and isinstance(dflt.func, ast.Name)
                    and dflt.func.id in ("list", "dict", "set")
                )
                if is_mutable_lit or is_mutable_call:
                    diagnostics.append({
                        "line": dflt.lineno,
                        "col": dflt.col_offset + 1,
                        "endCol": dflt.col_offset + 4,
                        "severity": "warning",
                        "code": "W004",
                        "message": f"Mutable default argument in '{node.name}()'; use None instead",
                    })
        elif isinstance(node, ast.Assign):
            for tgt in node.targets:
                if isinstance(tgt, ast.Name) and tgt.id in _SHADOWED_BUILTINS:
                    diagnostics.append({
                        "line": node.lineno,
                        "col": tgt.col_offset + 1,
                        "endCol": tgt.col_offset + 1 + len(tgt.id),
                        "severity": "warning",
                        "code": "W006",
                        "message": f"Shadows Python built-in name '{tgt.id}'",
                    })

        if hasattr(node, "body") and isinstance(getattr(node, "body"), list):
            _check_unreachable(node.body)
        if hasattr(node, "orelse") and isinstance(getattr(node, "orelse"), list):
            _check_unreachable(node.orelse)
        if hasattr(node, "finalbody") and isinstance(getattr(node, "finalbody"), list):
            _check_unreachable(node.finalbody)

    diagnostics.sort(key=lambda d: (d["line"], d["col"]))
    return json.dumps({"diagnostics": diagnostics, "symbols": symbols})


def format_code(source):
    if source is None:
        return ""
    lines = source.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    formatted = []
    blank_run = 0
    for raw in lines:
        expanded = raw.replace("\t", "    ").rstrip()
        if expanded == "":
            blank_run += 1
            if blank_run <= 2:
                formatted.append("")
        else:
            blank_run = 0
            formatted.append(expanded)

    while formatted and formatted[-1] == "":
        formatted.pop()
    return "\n".join(formatted) + ("\n" if formatted else "")


_repl_lock = threading.Lock()
_repl_namespace = {"__name__": "__main__", "__builtins__": builtins}


def repl_eval(statement, workspace_dir=None, reset=False):
    global _repl_namespace
    with _repl_lock:
        if reset:
            _repl_namespace = {"__name__": "__main__", "__builtins__": builtins}
            if not statement or not statement.strip():
                return json.dumps({"output": "", "error": "", "incomplete": False})

        src = (statement or "").rstrip()
        if not src:
            return json.dumps({"output": "", "error": "", "incomplete": False})

        abs_ws = os.path.abspath(workspace_dir) if workspace_dir and os.path.isdir(workspace_dir) else None
        added_ws = False
        if abs_ws and abs_ws not in sys.path:
            sys.path.insert(0, abs_ws)
            added_ws = True

        buf = StringIO()
        old_out, old_err = sys.stdout, sys.stderr
        sys.stdout = buf
        sys.stderr = buf
        err_text = ""
        incomplete = False
        try:
            try:
                code_obj = codeop.compile_command(src, "<repl>", "single")
                if code_obj is None:
                    incomplete = True
                else:
                    exec(code_obj, _repl_namespace)
            except SyntaxError:
                # Multi-line block fallback
                try:
                    code_obj = compile(src, "<repl>", "exec")
                    exec(code_obj, _repl_namespace)
                except BaseException:
                    err_text = traceback.format_exc()
            except BaseException:
                err_text = traceback.format_exc()
        finally:
            sys.stdout = old_out
            sys.stderr = old_err
            if added_ws and abs_ws in sys.path:
                try:
                    sys.path.remove(abs_ws)
                except ValueError:
                    pass

        return json.dumps({
            "output": buf.getvalue(),
            "error": err_text,
            "incomplete": incomplete,
        })


def _safe_parse_ast_for_completions(source):
    if not source:
        return None
    try:
        return ast.parse(source)
    except SyntaxError:
        lines = source.splitlines()
        cleaned = []
        for ln in lines:
            stripped = ln.rstrip()
            if stripped.endswith("."):
                indent = ln[: len(ln) - len(ln.lstrip())]
                cleaned.append(f"{indent}pass")
            else:
                cleaned.append(ln)
        try:
            return ast.parse("\n".join(cleaned))
        except Exception:
            return None
    except Exception:
        return None


def _infer_builtin_type_from_expr(expr):
    if isinstance(expr, ast.Constant):
        if isinstance(expr.value, str):
            return str
        if isinstance(expr.value, float):
            return float
        if isinstance(expr.value, int) and not isinstance(expr.value, bool):
            return int
    elif isinstance(expr, (ast.JoinedStr,)):
        return str
    elif isinstance(expr, (ast.List, ast.ListComp)):
        return list
    elif isinstance(expr, (ast.Dict, ast.DictComp)):
        return dict
    elif isinstance(expr, (ast.Set, ast.SetComp)):
        return set
    elif isinstance(expr, ast.Tuple):
        return tuple
    elif isinstance(expr, ast.Call) and isinstance(expr.func, ast.Name):
        mapping = {
            "str": str,
            "list": list,
            "dict": dict,
            "set": set,
            "tuple": tuple,
            "int": int,
            "float": float,
        }
        return mapping.get(expr.func.id)
    return None


def get_dot_completions(before_cursor, source="", workspace_dir=None):
    results = []
    seen = set()
    line_text = (before_cursor or "").split("\n")[-1]
    if "." not in line_text:
        return json.dumps(results)

    left_part, _, prefix = line_text.rpartition(".")
    expr_match = []
    for ch in reversed(left_part):
        if ch.isalnum() or ch in ("_", "."):
            expr_match.append(ch)
        else:
            break
    dotted_token = "".join(reversed(expr_match)).strip(".")
    stripped_left = left_part.rstrip()

    target_obj = None
    target_label = dotted_token
    literal_type = None

    if stripped_left.endswith(('"', "'")):
        literal_type = str
        target_label = "str"
    elif stripped_left.endswith("]"):
        literal_type = list
        target_label = "list"
    elif stripped_left.endswith("}"):
        literal_type = dict
        target_label = "dict"

    tree = _safe_parse_ast_for_completions(source) if (source and not literal_type) else None
    import_aliases = {}
    from_imports = {}
    var_types = {}
    class_defs = {}

    if tree is not None:
        assign_nodes = []
        for node in ast.walk(tree):
            if isinstance(node, ast.Import):
                for alias in node.names:
                    if alias.asname:
                        import_aliases[alias.asname] = alias.name
                    else:
                        top_mod = alias.name.split(".")[0]
                        import_aliases[top_mod] = top_mod
            elif isinstance(node, ast.ImportFrom) and node.module:
                for alias in node.names:
                    if alias.name != "*":
                        bound = alias.asname or alias.name
                        from_imports[bound] = (node.module, alias.name)
            elif isinstance(node, ast.ClassDef):
                class_defs[node.name] = node
            elif isinstance(node, ast.Assign):
                assign_nodes.append(node)

        for node in assign_nodes:
            inferred = _infer_builtin_type_from_expr(node.value)
            class_call = (
                node.value.func.id
                if isinstance(node.value, ast.Call) and isinstance(node.value.func, ast.Name)
                else None
            )
            for tgt in node.targets:
                if isinstance(tgt, ast.Name):
                    if inferred is not None:
                        var_types[tgt.id] = inferred
                    elif class_call and class_call in class_defs:
                        var_types[tgt.id] = class_call
                    elif class_call and class_call in from_imports:
                        mod_n, obj_n = from_imports[class_call]
                        var_types[tgt.id] = ("from_type", mod_n, obj_n)

    if literal_type is not None:
        target_obj = literal_type
    elif dotted_token:
        root_name = dotted_token.split(".")[0]
        if dotted_token == root_name:
            if root_name in var_types:
                hint = var_types[root_name]
                if isinstance(hint, tuple) and len(hint) == 3 and hint[0] == "from_type":
                    try:
                        mod = importlib.import_module(hint[1])
                        cls_obj = getattr(mod, hint[2], None)
                        if isinstance(cls_obj, type):
                            target_obj = cls_obj
                            target_label = hint[2]
                    except Exception:
                        target_obj = None
                elif isinstance(hint, str) and hint in class_defs:
                    cls_node = class_defs[hint]
                    for item in cls_node.body:
                        if isinstance(item, (ast.FunctionDef, ast.AsyncFunctionDef)) and not item.name.startswith("_"):
                            if prefix and not item.name.startswith(prefix):
                                continue
                            if item.name not in seen:
                                seen.add(item.name)
                                results.append({
                                    "label": item.name,
                                    "kind": "function",
                                    "detail": f"{hint}.{item.name}",
                                })
                    return json.dumps(results[:40])
                else:
                    target_obj = hint
                    target_label = getattr(hint, "__name__", root_name)
            elif root_name in class_defs:
                cls_node = class_defs[root_name]
                for item in cls_node.body:
                    if isinstance(item, (ast.FunctionDef, ast.AsyncFunctionDef)) and not item.name.startswith("_"):
                        if prefix and not item.name.startswith(prefix):
                            continue
                        if item.name not in seen:
                            seen.add(item.name)
                            results.append({
                                "label": item.name,
                                "kind": "function",
                                "detail": f"{root_name}.{item.name}",
                            })
                return json.dumps(results[:40])

    if target_obj is None and dotted_token:
        root_name = dotted_token.split(".")[0]
        remainder = dotted_token.split(".")[1:]
        abs_ws = os.path.abspath(workspace_dir) if workspace_dir and os.path.isdir(workspace_dir) else None
        added_ws = False
        if abs_ws and abs_ws not in sys.path:
            sys.path.insert(0, abs_ws)
            added_ws = True

        try:
            if root_name in from_imports:
                mod_name, obj_name = from_imports[root_name]
                mod = importlib.import_module(mod_name)
                cur = getattr(mod, obj_name, None)
                for part in remainder:
                    cur = getattr(cur, part, None)
                target_obj = cur
                target_label = dotted_token
            else:
                if root_name in import_aliases:
                    mapped_root = import_aliases[root_name]
                    full_mod_name = ".".join([mapped_root] + remainder)
                else:
                    full_mod_name = dotted_token

                try:
                    target_obj = importlib.import_module(full_mod_name)
                    target_label = full_mod_name
                except Exception:
                    base_mod_name = import_aliases.get(root_name, root_name)
                    cur = importlib.import_module(base_mod_name)
                    for part in remainder:
                        cur = getattr(cur, part, None)
                        if cur is None:
                            break
                    target_obj = cur
                    target_label = dotted_token
        except Exception:
            target_obj = None
        finally:
            if added_ws and abs_ws in sys.path:
                try:
                    sys.path.remove(abs_ws)
                except ValueError:
                    pass

    if target_obj is not None:
        try:
            for attr in dir(target_obj):
                if attr.startswith("_"):
                    continue
                if prefix and not attr.lower().startswith(prefix.lower()):
                    continue
                if attr in seen:
                    continue
                seen.add(attr)
                try:
                    val = getattr(target_obj, attr, None)
                    kind = "function" if callable(val) else "property"
                except Exception:
                    kind = "property"
                results.append({
                    "label": attr,
                    "kind": kind,
                    "detail": f"{target_label}.{attr}",
                })
                if len(results) >= 40:
                    break
        except Exception:
            pass

    results.sort(key=lambda item: (0 if not prefix or item["label"].startswith(prefix) else 1, item["label"].lower()))
    return json.dumps(results[:40])


def rename_symbol(source, old_name, new_name):
    old_id = (old_name or "").strip()
    new_id = (new_name or "").strip()
    if not old_id or not old_id.isidentifier():
        return json.dumps({"ok": False, "count": 0, "code": source or "", "error": "Select a valid identifier to rename"})
    if not new_id or not new_id.isidentifier():
        return json.dumps({"ok": False, "count": 0, "code": source or "", "error": "New name must be a valid Python identifier"})
    if keyword.iskeyword(new_id):
        return json.dumps({"ok": False, "count": 0, "code": source or "", "error": f"'{new_id}' is a Python keyword"})
    if old_id == new_id:
        return json.dumps({"ok": True, "count": 0, "code": source or "", "error": ""})

    text = source or ""
    lines = text.splitlines(keepends=True)
    line_starts = []
    pos = 0
    for ln in lines:
        line_starts.append(pos)
        pos += len(ln)

    spans = []
    try:
        for tok in tokenize.generate_tokens(StringIO(text).readline):
            if tok.type == tokenize.NAME and tok.string == old_id:
                s_row, s_col = tok.start
                e_row, e_col = tok.end
                if 1 <= s_row <= len(line_starts) and 1 <= e_row <= len(line_starts):
                    start_off = line_starts[s_row - 1] + s_col
                    end_off = line_starts[e_row - 1] + e_col
                    if text[start_off:end_off] == old_id:
                        spans.append((start_off, end_off))
    except tokenize.TokenError:
        # Partial tokenization still yields spans gathered before EOF error
        pass
    except Exception as ex:
        return json.dumps({"ok": False, "count": 0, "code": text, "error": str(ex)})

    if not spans:
        return json.dumps({"ok": True, "count": 0, "code": text, "error": ""})

    out_parts = []
    last = 0
    for start_off, end_off in spans:
        if start_off < last:
            continue
        out_parts.append(text[last:start_off])
        out_parts.append(new_id)
        last = end_off
    out_parts.append(text[last:])

    return json.dumps({
        "ok": True,
        "count": len(spans),
        "code": "".join(out_parts),
        "error": "",
    })


def get_installed_modules(workspace_dir=None):
    modules = []
    seen = set()

    abs_ws = os.path.abspath(workspace_dir) if workspace_dir and os.path.isdir(workspace_dir) else None
    if abs_ws:
        try:
            for fn in sorted(os.listdir(abs_ws)):
                if fn.endswith(".py") and not fn.startswith("_"):
                    mod_name = fn[:-3]
                    if mod_name.isidentifier() and mod_name not in seen:
                        seen.add(mod_name)
                        modules.append({"name": mod_name, "category": "workspace"})
        except Exception:
            pass

    try:
        stdlib_names = getattr(sys, "stdlib_module_names", frozenset())
        for mod_info in pkgutil.iter_modules():
            name = mod_info.name
            if not name or name.startswith("_") or name in seen:
                continue
            seen.add(name)
            cat = "stdlib" if name in stdlib_names else "installed"
            modules.append({"name": name, "category": cat})

        for name in sorted(stdlib_names):
            if name and not name.startswith("_") and name not in seen:
                seen.add(name)
                modules.append({"name": name, "category": "stdlib"})
    except Exception:
        pass

    order = {"workspace": 0, "installed": 1, "stdlib": 2}
    modules.sort(key=lambda m: (order.get(m["category"], 3), m["name"].lower()))
    return json.dumps(modules[:300])


def get_code_metrics(source):
    text = source or ""
    lines = text.splitlines()
    total_lines = len(lines)
    blank_lines = sum(1 for ln in lines if not ln.strip())
    comment_lines = sum(1 for ln in lines if ln.lstrip().startswith("#"))
    code_lines = max(0, total_lines - blank_lines - comment_lines)

    functions = 0
    classes = 0
    imports = 0
    try:
        tree = ast.parse(text)
        for node in ast.walk(tree):
            if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef)):
                functions += 1
            elif isinstance(node, ast.ClassDef):
                classes += 1
            elif isinstance(node, (ast.Import, ast.ImportFrom)):
                imports += 1
    except Exception:
        pass

    return json.dumps({
        "total_lines": total_lines,
        "code_lines": code_lines,
        "comment_lines": comment_lines,
        "blank_lines": blank_lines,
        "functions": functions,
        "classes": classes,
        "imports": imports,
        "characters": len(text),
    })

