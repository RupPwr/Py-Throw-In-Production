import builtins
import ctypes
import queue
import sys
import threading
import time
import traceback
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
            # If greater than 1, cleanup by resetting exception
            ctypes.pythonapi.PyThreadState_SetAsyncExc(ctypes.c_ulong(thread_ident), None)
            return False
        return True
    except Exception:
        return False


class LiveTerminalWriter:
    def __init__(self, session):
        self.session = session
        self._line_counter = 0

    def write(self, text):
        # 1. Immediate cancellation check
        if self.session.is_cancelled:
            raise KeyboardInterrupt("Execution cancelled")

        if not text:
            return

        text_str = str(text)

        # 2. Write to session internal buffer
        try:
            self.session.output_buffer.write(text_str)
        except Exception:
            pass

        # 3. Stream directly to Java/Kotlin callback if session is active and not cancelled
        cb = self.session.callback
        if cb is not None and not self.session.is_cancelled:
            try:
                cb.write(text_str)
            except Exception:
                pass

        # 4. Check again in case cancellation occurred during callback dispatch
        if self.session.is_cancelled:
            raise KeyboardInterrupt("Execution cancelled")

        # Micro-throttle on frequent newlines during massive tight loops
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
    def __init__(self, session_id, code, callback=None):
        self.session_id = str(session_id)
        self.code = code
        self.callback = callback
        self.namespace = {
            "__builtins__": __builtins__,
            "__name__": "__main__",
            "__doc__": None,
            "__package__": None,
        }
        self.output_buffer = StringIO()
        self.input_queue = queue.Queue()
        self.waiting_for_input = False
        self.is_cancelled = False
        self.is_complete = False
        self.status = "IDLE"  # IDLE, RUNNING, COMPLETED, FAILED, CANCELLED, TIMEOUT
        self.worker_thread = None
        self.thread_ident = None
        self.bytecode = None
        self.syntax_error = None
        self.writer = LiveTerminalWriter(self)
        self._lock = threading.RLock()

        try:
            self.bytecode = compile(code, "<string>", "exec")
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
            # Detach callback so no further writes reach Java/Kotlin UI
            self.callback = None
            # Unblock any pending input() wait
            try:
                self.input_queue.put_nowait("")
            except Exception:
                pass
            # Terminate running thread immediately via async exception
            if self.thread_ident and self.worker_thread and self.worker_thread.is_alive():
                _raise_async_exception(self.thread_ident, KeyboardInterrupt)


# Session registry & multiplexed stream management
_active_sessions = {}       # session_id -> ExecutionSession
_thread_to_session = {}     # thread_ident -> session_id
_registry_lock = threading.RLock()
_current_active_session_id = None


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
    """
    Thread-safe stream that routes stdout/stderr to the appropriate session's LiveTerminalWriter.
    Guarantees that old or terminated execution threads can never write to new execution sessions.
    """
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


# Replace sys.stdout and sys.stderr with MultiplexedStream once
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

    # Check if input is already queued
    try:
        return str(session.input_queue.get_nowait())
    except queue.Empty:
        pass

    session.waiting_for_input = True

    # Notify Android UI that input is requested
    cb = session.callback
    if cb is not None and hasattr(cb, "onWaitingForInput"):
        try:
            cb.onWaitingForInput(str(prompt))
        except Exception:
            pass

    # Wait for user input from queue in background thread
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


# Override Python's builtin input with custom non-blocking live terminal input
builtins.input = custom_input


def reset_interpreter():
    """Cancels all active sessions and cleans up registry."""
    cancel_execution()
    with _registry_lock:
        _active_sessions.clear()
        _thread_to_session.clear()
        global _current_active_session_id
        _current_active_session_id = None


def cancel_execution(session_id=None):
    """
    Terminates the specified session or all active sessions.
    Immediately cancels the Python thread and detaches callbacks.
    """
    with _registry_lock:
        if session_id:
            session = _active_sessions.get(str(session_id))
            if session:
                session.cancel()
        else:
            for s in list(_active_sessions.values()):
                s.cancel()


def execute_statement(code, callback=None, timeout=300, max_output_chars=500000, session_id=None):
    """
    Executes Python code in a dedicated ExecutionSession.
    Guarantees thread-level isolation, real cancellation on Back, and output protection.
    """
    if not code or code.isspace():
        return ["", "idle"]

    # Cancel any previous running session before starting a new one
    cancel_execution()

    if session_id is None:
        session_id = f"sess_{int(time.time() * 1000)}"
    else:
        session_id = str(session_id)

    session = ExecutionSession(session_id, code, callback)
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

    def _run():
        tid = threading.current_thread().ident
        session.thread_ident = tid
        with _registry_lock:
            _thread_to_session[tid] = session.session_id

        try:
            if session.is_cancelled:
                raise KeyboardInterrupt("Execution cancelled before start")

            exec(session.bytecode, session.namespace)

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
