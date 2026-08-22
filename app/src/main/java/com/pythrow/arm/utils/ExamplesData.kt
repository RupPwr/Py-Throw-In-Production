package com.pythrow.arm.utils

import com.pythrow.arm.ui.adapters.Example

object ExamplesData {

    fun getAllExamples(): List<Example> = listOf(
        Example(
            id = 1,
            title = "Hello World",
            category = "Basics",
            level = "Beginner",
            description = "Your first Python program, and how print() actually works",
            code = """
                # print() sends text to the screen. It is usually the first
                # function every Python programmer learns.
                print("Hello, World!")

                # You can print multiple values in one call.
                # Python joins them with a space by default.
                print("Hello", "World", "from Python")

                # sep changes the separator, end changes what is printed
                # after the text (default is a newline).
                print("Hello", "World", sep=" - ", end="!\n")
            """.trimIndent(),
            tags = listOf("printing", "basics")
        ),
        Example(
            id = 2,
            title = "Variables & Types",
            category = "Basics",
            level = "Beginner",
            description = "How Python stores data and the core built-in types",
            code = """
                # A variable is just a name that points to a value.
                # Python figures out the type automatically -- you never
                # declare it yourself.
                name = "Python"       # str  (text)
                age = 30               # int  (whole number)
                height = 5.9            # float (decimal number)
                is_fun = True          # bool (True or False)

                print(f"Name: {name}, Age: {age}, Height: {height}, Fun: {is_fun}")

                # type() tells you what kind of value a variable holds.
                print(type(name), type(age), type(height), type(is_fun))

                # Variables can be reassigned to a different type at any time.
                age = "thirty"
                print(f"age is now a {type(age).__name__}: {age}")
            """.trimIndent(),
            tags = listOf("variables", "types", "basics")
        ),
        Example(
            id = 3,
            title = "Conditional Statements",
            category = "Control Flow",
            level = "Beginner",
            description = "Making decisions in code with if, elif, and else",
            code = """
                # A conditional runs different code depending on whether
                # a test is True or False.
                age = 20

                if age < 13:
                    print("You are a child")
                elif age < 18:
                    print("You are a teenager")
                else:
                    print("You are an adult")

                # Conditions can be combined with 'and' / 'or'.
                has_ticket = True
                is_adult = age >= 18

                if is_adult and has_ticket:
                    print("Entry allowed")
                else:
                    print("Entry denied")
            """.trimIndent(),
            tags = listOf("if-else", "conditions")
        ),
        Example(
            id = 4,
            title = "Loops - For",
            category = "Control Flow",
            level = "Beginner",
            description = "Repeating actions with for loops and range()",
            code = """
                # range(5) generates the numbers 0, 1, 2, 3, 4.
                # The for loop runs its body once for each of them.
                for i in range(5):
                    print(f"Number: {i}")

                # range can also take a start, stop, and step.
                print("---")
                for i in range(2, 10, 2):
                    print(f"Even number: {i}")

                # You can loop directly over items in a list, not just numbers.
                print("---")
                colors = ["red", "green", "blue"]
                for color in colors:
                    print(f"Color: {color}")
            """.trimIndent(),
            tags = listOf("loops", "iteration")
        ),
        Example(
            id = 5,
            title = "Loops - While",
            category = "Control Flow",
            level = "Beginner",
            description = "Repeating code until a condition becomes false",
            code = """
                # A while loop keeps running as long as its condition is True.
                # You are responsible for changing something inside the loop,
                # otherwise it will run forever.
                count = 0
                while count < 5:
                    print(f"Count: {count}")
                    count += 1

                # 'break' exits a loop early.
                print("---")
                number = 0
                while True:
                    if number == 3:
                        print("Found 3, stopping the loop")
                        break
                    print(f"Checking: {number}")
                    number += 1
            """.trimIndent(),
            tags = listOf("loops", "while")
        ),
        Example(
            id = 6,
            title = "Lists",
            category = "Data Structures",
            level = "Beginner",
            description = "Storing, changing, and reading ordered collections",
            code = """
                # A list is an ordered, changeable collection of items.
                fruits = ["apple", "banana", "cherry"]

                fruits.append("date")        # add to the end
                print("After append:", fruits)

                fruits.remove("banana")      # remove a specific value
                print("After remove:", fruits)

                print("First item:", fruits[0])     # indexing starts at 0
                print("Last item:", fruits[-1])      # -1 means "last"
                print("Total items:", len(fruits))

                # Slicing grabs a range of items: [start:stop]
                print("First two:", fruits[0:2])
            """.trimIndent(),
            tags = listOf("lists", "arrays")
        ),
        Example(
            id = 7,
            title = "Dictionaries",
            category = "Data Structures",
            level = "Beginner",
            description = "Storing data as key-value pairs for fast lookup",
            code = """
                # A dictionary maps keys to values, similar to a real
                # dictionary mapping a word to its meaning.
                person = {
                    "name": "John",
                    "age": 30,
                    "city": "New York"
                }

                print(person["name"])          # direct access by key
                print(person.get("age"))       # safer access (won't crash)
                print(person.get("email", "N/A"))  # default if key is missing

                # Adding or updating a value
                person["email"] = "john@example.com"
                print(person)

                # Looping over a dictionary's keys and values
                for key, value in person.items():
                    print(f"{key}: {value}")
            """.trimIndent(),
            tags = listOf("dictionaries", "data")
        ),
        Example(
            id = 8,
            title = "Functions",
            category = "Functions",
            level = "Beginner",
            description = "Packaging reusable logic with parameters and return values",
            code = """
                # A function lets you reuse a block of code with different inputs.
                def greet(name):
                    return f"Hello, {name}!"

                result = greet("Alice")
                print(result)

                # Functions can take multiple parameters and have default values.
                def introduce(name, age=18):
                    return f"{name} is {age} years old"

                print(introduce("Bob"))          # uses the default age
                print(introduce("Carla", 25))    # overrides the default
            """.trimIndent(),
            tags = listOf("functions", "def")
        ),
        Example(
            id = 9,
            title = "String Methods",
            category = "Strings",
            level = "Intermediate",
            description = "Common built-in tools for cleaning and transforming text",
            code = """
                text = "  Python Programming  "

                print(f"Upper : '{text.upper()}'")
                print(f"Lower : '{text.lower()}'")
                print(f"Strip : '{text.strip()}'")       # removes outer whitespace
                print(f"Replace: '{text.replace('Python', 'Java')}'")

                # Splitting a string into a list, and joining it back
                words = text.strip().split(" ")
                print("Split:", words)
                print("Joined with -:", "-".join(words))

                # Checking string content
                print("Starts with 'Py'?", text.strip().startswith("Py"))
            """.trimIndent(),
            tags = listOf("strings", "methods")
        ),
        Example(
            id = 10,
            title = "List Comprehension",
            category = "Advanced",
            level = "Intermediate",
            description = "A compact, Pythonic way to build lists from other lists",
            code = """
                # List comprehension: [expression for item in iterable]
                # This builds a list of squares from 0 to 9.
                squares = [x**2 for x in range(10)]
                print("Squares:", squares)

                # You can add a condition to filter items.
                evens = [x for x in range(20) if x % 2 == 0]
                print("Evens:", evens)

                # The equivalent using a normal loop, for comparison:
                evens_classic = []
                for x in range(20):
                    if x % 2 == 0:
                        evens_classic.append(x)
                print("Same result with a loop:", evens_classic)
            """.trimIndent(),
            tags = listOf("comprehension", "lists")
        ),
        Example(
            id = 11,
            title = "Simulated File Save & Load",
            category = "Files",
            level = "Intermediate",
            description = "Using io.StringIO to practice file-style reading and writing when real disk access is blocked",
            code = """
                import io

                # This sandbox blocks real file access, so io.StringIO gives
                # us an in-memory object that behaves exactly like a file:
                # it supports .write(), .read(), and .seek().
                virtual_file = io.StringIO()

                # "Save" content, just like writing to a real file.
                virtual_file.write("Hello, File!\\n")
                virtual_file.write("This is line two.")
                print("Saved content to the virtual file.")

                # Move the read pointer back to the start before reading,
                # exactly as you would need to with a real file.
                virtual_file.seek(0)

                # "Load" content back out.
                content = virtual_file.read()
                print("Loaded content:")
                print(content)

                virtual_file.close()
            """.trimIndent(),
            tags = listOf("files", "sandbox", "io")
        ),
        Example(
            id = 12,
            title = "Exception Handling",
            category = "Error Handling",
            level = "Intermediate",
            description = "Catching and responding to errors instead of crashing",
            code = """
                # try/except lets your program recover from errors gracefully
                # instead of stopping completely.
                try:
                    num = int("abc")
                except ValueError:
                    print("Invalid number format")
                finally:
                    # finally always runs, whether an error happened or not.
                    print("Attempt finished")

                # You can catch multiple specific error types.
                def safe_divide(a, b):
                    try:
                        return a / b
                    except ZeroDivisionError:
                        return "Cannot divide by zero"
                    except TypeError:
                        return "Both values must be numbers"

                print(safe_divide(10, 2))
                print(safe_divide(10, 0))
                print(safe_divide(10, "two"))
            """.trimIndent(),
            tags = listOf("exceptions", "try-except")
        ),
        Example(
            id = 13,
            title = "Lambda Functions",
            category = "Functions",
            level = "Intermediate",
            description = "Small, unnamed functions for quick, one-line logic",
            code = """
                # A lambda is a short function with no name, useful when you
                # need a small function only once, often as an argument.
                square = lambda x: x**2
                print(square(5))

                # Equivalent using a normal function, for comparison:
                def square_normal(x):
                    return x**2
                print(square_normal(5))

                # Lambdas are commonly used with map(), filter(), and sorted().
                numbers = [1, 2, 3, 4, 5]
                doubled = list(map(lambda x: x * 2, numbers))
                print("Doubled:", doubled)

                pairs = [(1, "b"), (2, "a"), (3, "c")]
                sorted_pairs = sorted(pairs, key=lambda pair: pair[1])
                print("Sorted by letter:", sorted_pairs)
            """.trimIndent(),
            tags = listOf("lambda", "functions")
        ),
        Example(
            id = 14,
            title = "Class Definition",
            category = "OOP",
            level = "Intermediate",
            description = "Building your own object type with attributes and methods",
            code = """
                # A class is a blueprint for creating objects.
                # __init__ runs automatically when a new object is created,
                # and 'self' refers to the specific object being built.
                class Person:
                    def __init__(self, name, age):
                        self.name = name
                        self.age = age

                    def display(self):
                        print(f"{self.name} is {self.age} years old")

                    def have_birthday(self):
                        self.age += 1
                        print(f"Happy birthday, {self.name}! Now {self.age}.")

                # Creating (instantiating) an object from the class.
                p = Person("Bob", 25)
                p.display()
                p.have_birthday()
                p.display()
            """.trimIndent(),
            tags = listOf("classes", "oop")
        ),
        Example(
            id = 15,
            title = "Inheritance",
            category = "OOP",
            level = "Advanced",
            description = "Sharing and overriding behavior between related classes",
            code = """
                # Inheritance lets a class reuse the behavior of another
                # class ("parent") and customize only what is different.
                class Animal:
                    def __init__(self, name):
                        self.name = name

                    def sound(self):
                        return "Some generic sound"

                    def describe(self):
                        return f"{self.name} says {self.sound()}"

                class Dog(Animal):
                    def sound(self):          # overrides the parent's method
                        return "Woof!"

                class Cat(Animal):
                    def sound(self):
                        return "Meow!"

                animals = [Dog("Rex"), Cat("Whiskers"), Animal("Creature")]
                for animal in animals:
                    print(animal.describe())
            """.trimIndent(),
            tags = listOf("inheritance", "oop")
        ),
        Example(
            id = 16,
            title = "Map & Filter",
            category = "Functional",
            level = "Intermediate",
            description = "Transforming and selecting data without writing manual loops",
            code = """
                numbers = [1, 2, 3, 4, 5]

                # map() applies a function to every item and returns
                # a new sequence of the results.
                squared = list(map(lambda x: x**2, numbers))
                print("Squared:", squared)

                # filter() keeps only the items where the function
                # returns True.
                evens = list(filter(lambda x: x % 2 == 0, numbers))
                print("Evens:", evens)

                # map() and filter() can be chained together.
                even_squares = list(map(lambda x: x**2, filter(lambda x: x % 2 == 0, numbers)))
                print("Squares of evens:", even_squares)
            """.trimIndent(),
            tags = listOf("map", "filter", "functional")
        ),
        Example(
            id = 17,
            title = "Decorators",
            category = "Advanced",
            level = "Advanced",
            description = "Wrapping a function to add behavior before or after it runs",
            code = """
                # A decorator is a function that takes another function
                # and returns a modified version of it, without changing
                # the original function's code.
                def my_decorator(func):
                    def wrapper():
                        print("Before function call")
                        func()
                        print("After function call")
                    return wrapper

                @my_decorator
                def say_hello():
                    print("Hello!")

                say_hello()

                # A practical use: timing how long a function takes.
                import time

                def timer(func):
                    def wrapper():
                        start = time.time()
                        func()
                        elapsed = time.time() - start
                        print(f"Took {elapsed:.6f} seconds")
                    return wrapper

                @timer
                def slow_task():
                    total = sum(range(1_000_000))

                slow_task()
            """.trimIndent(),
            tags = listOf("decorators", "advanced")
        ),
        Example(
            id = 18,
            title = "Generators",
            category = "Advanced",
            level = "Advanced",
            description = "Producing values one at a time instead of building a full list in memory",
            code = """
                # A generator uses 'yield' instead of 'return'.
                # It pauses after each value and resumes where it left off,
                # which saves memory for large or infinite sequences.
                def fibonacci(n):
                    a, b = 0, 1
                    for _ in range(n):
                        yield a
                        a, b = b, a + b

                for num in fibonacci(7):
                    print(num, end=" ")
                print()

                # You can also pull values manually with next().
                gen = fibonacci(3)
                print(next(gen))
                print(next(gen))
                print(next(gen))
            """.trimIndent(),
            tags = listOf("generators", "yield")
        ),
        Example(
            id = 19,
            title = "JSON Handling",
            category = "Advanced",
            level = "Intermediate",
            description = "Converting between Python objects and JSON text",
            code = """
                import json

                # dumps() converts a Python object into a JSON string.
                data = {"name": "Alice", "age": 30, "hobbies": ["reading", "coding"]}
                json_str = json.dumps(data, indent=2)
                print("JSON string:")
                print(json_str)

                # loads() converts a JSON string back into Python objects.
                parsed = json.loads(json_str)
                print("Parsed name:", parsed["name"])
                print("Parsed hobbies:", parsed["hobbies"])
            """.trimIndent(),
            tags = listOf("json", "data")
        ),
        Example(
            id = 20,
            title = "Regular Expressions",
            category = "Advanced",
            level = "Advanced",
            description = "Finding and validating patterns in text with the re module",
            code = """
                import re

                text = "My email is john@example.com and backup is jane99@work.org"
                pattern = r"[\\w.-]+@[\\w.-]+\\.\\w+"

                # search() finds the first match.
                match = re.search(pattern, text)
                if match:
                    print("First match:", match.group())

                # findall() returns every match in the text.
                all_matches = re.findall(pattern, text)
                print("All matches:", all_matches)

                # sub() replaces matches with something else.
                masked = re.sub(pattern, "[hidden email]", text)
                print("Masked:", masked)
            """.trimIndent(),
            tags = listOf("regex", "patterns")
        )
    )
}