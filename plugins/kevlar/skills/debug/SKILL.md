---
name: debug
description: Find the cause of a problem in a Java project before changing code. For a bug, an exception, a failing or flaky test, a wrong result, a slow request, a memory problem, or a Maven or Gradle build that fails. Reproduces it, states a cause that can be proven wrong, tests it, then fixes the cause with a test. Use when something does not work and the reason is not obvious, when the user pastes a stack trace or a build error, or after two attempts to fix the same problem.
argument-hint: "[problem]"
license: MIT
---

# Debug

This skill finds the cause of a problem, and then fixes it. A change that makes the message disappear without explaining it is not a fix.

## 1. Collect the facts

- Read the complete message. In a stack trace, read the last `Caused by` first, and then the first line that belongs to the project.
- Write down what happens, what should happen, and since when. If it worked before, look at what changed: `git log`, a dependency, a setting, the data, the JDK.
- Do not change code yet.

For a Maven or Gradle build that fails, look in [build-failures.md](build-failures.md) first.

## 2. Reproduce it

Find the smallest command that shows the problem each time: one test, one request, one file. Write a test for it if possible.

- **It fails only sometimes:** run it many times, with `@RepeatedTest(100)` or a loop in the shell. Look for time, order, shared state, threads, and ports. Change the order of the tests.
- **It fails only in CI:** compare the operating system, the JDK, the time zone, the locale, the number of processors, the case of file names, and files that git ignores.
- **It fails only in production:** compare the data, the settings and the versions. Ask the user for logs. Do not connect to production yourself.

If you cannot reproduce it, say so. Add a log or a check that gives the missing fact the next time, and do not claim a fix.

## 3. State a cause

Write one sentence: "X happens because Y. If that is true, then Z must be visible." Z is something that you can check now, and that would be different if the cause were another one.

Then check Z with the cheapest means:

- a log line, a debugger or a small test at the border between two parts, to see on which side the value is already wrong;
- `git bisect run <command>` if an older commit works;
- a comparison with a similar case that works;
- for a hang: `jcmd <pid> Thread.print`, several times;
- for memory: `jcmd <pid> GC.class_histogram`, or a heap dump. A heap dump contains real data, so never commit or send it;
- for a slow program: Java Flight Recorder, and for a query its `EXPLAIN`.

Change one thing at a time. If Z is not there, the cause is wrong. Write that down, remove the trial, and state another one. Do not adjust the sentence to save it.

## 4. Fix the cause

1. Write a test that fails because of the cause.
2. Make the smallest change that removes the cause, at the place where the wrong value is created, not where it is noticed.
3. See the test pass. Then remove the fix for a moment, and see the test fail again. This proves that the fix is what helped.
4. Look for the same mistake in similar code. Report what you find outside the task.
5. Run every check of the project. Remove the logs and trials that you added.

These are not fixes: a longer timeout, a `sleep`, a retry, a `catch` that ignores the exception, a null check without knowing why the value is null, a disabled test, or an upgrade "that may help".

## 5. Stop after two failed fixes

If two fixes did not solve the problem, do not try a third one of the same kind. The picture of the system is probably wrong.

1. List what is proven, what is assumed, and what each attempt showed.
2. Check the assumptions, starting with the one that seems most obvious: does this code run at all, with this version, this setting and this file?
3. Ask whether the design is the problem, for example if each fix creates a new failure somewhere else.
4. If you still have no cause that you can check, give the user the list and your recommendation for the next step.

## 6. Report

- The cause, in one or two sentences that somebody can understand who does not know the code.
- The proof, and the fix with its test.
- What else has the same problem.
- What you could not check.
