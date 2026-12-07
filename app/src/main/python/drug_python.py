"""Выполнение пользовательского Python для инструмента python_exec.

Это не граница безопасности уровня ОС: код работает в процессе приложения.
Сеть и процессы включаются в настройках «Python» и по умолчанию отключены.
Дополнительно действуют таймаут по строкам и лимит вывода.
"""

import io
import json
import os
import sys
import time
import traceback

MAX_OUTPUT = 16000
MAX_ERROR = 4000

_NETWORK_MODULES = {
    "socket", "_socket", "ssl", "http", "urllib", "ftplib", "smtplib",
    "telnetlib", "xmlrpc", "webbrowser",
}
_PROCESS_MODULES = {"subprocess", "ctypes", "multiprocessing"}

_BLOCKED_NOW = set()


class _ImportBlocker:
    def find_spec(self, fullname, path=None, target=None):
        root = fullname.split(".")[0]
        if root in _BLOCKED_NOW:
            kind = "сеть" if root in _NETWORK_MODULES else "процессы"
            raise ImportError(
                "Модуль %s отключён в настройках Python (%s)." % (fullname, kind)
            )
        return None


def _blocked_call(*args, **kwargs):
    raise PermissionError(
        "Запуск процессов и системных команд отключён в настройках Python."
    )


_PROCESS_FUNCTIONS = (
    "system", "popen", "fork", "forkpty",
    "execv", "execve", "execvp", "execvpe", "execl", "execle", "execlp", "execlpe",
    "spawnv", "spawnve", "spawnvp", "spawnvpe", "spawnl", "spawnle", "spawnlp", "spawnlpe",
    "posix_spawn", "posix_spawnp",
)
_ORIGINAL_OS = {
    name: getattr(os, name) for name in _PROCESS_FUNCTIONS if hasattr(os, name)
}

_IMPORT_BLOCKER = _ImportBlocker()
if not any(isinstance(finder, _ImportBlocker) for finder in sys.meta_path):
    sys.meta_path.insert(0, _IMPORT_BLOCKER)


def _apply_policy(allow_network, allow_processes):
    global _BLOCKED_NOW
    blocked = set()
    if not allow_network:
        blocked |= _NETWORK_MODULES
    if not allow_processes:
        blocked |= _PROCESS_MODULES
    _BLOCKED_NOW = blocked

    for name in list(sys.modules):
        if name.split(".")[0] in blocked:
            sys.modules.pop(name, None)

    for name, function in _ORIGINAL_OS.items():
        setattr(os, name, function)
    if not allow_processes:
        for name in _PROCESS_FUNCTIONS:
            if hasattr(os, name):
                setattr(os, name, _blocked_call)


def _run_code(code, timeout, max_output, max_error):
    buffer = io.StringIO()
    old_stdout, old_stderr = sys.stdout, sys.stderr
    sys.stdout = sys.stderr = buffer
    deadline = time.monotonic() + timeout

    def tracer(frame, event, arg):
        if time.monotonic() > deadline:
            raise TimeoutError(
                "Превышено время выполнения Python (%s с)." % int(timeout)
            )
        return tracer

    try:
        sys.settrace(tracer)
        namespace = {"__name__": "__main__", "__doc__": None}
        exec(compile(code, "<drug>", "exec"), namespace)
        return True, buffer.getvalue()[:max_output]
    except BaseException as error:
        partial = buffer.getvalue()[-min(2000, max_output):]
        details = traceback.format_exc()[-max_error:]
        message = str(error) or error.__class__.__name__
        if partial.strip():
            message += "\n\nВывод до ошибки:\n" + partial
        return False, message + "\n\n" + details
    finally:
        sys.settrace(None)
        sys.stdout, sys.stderr = old_stdout, old_stderr


def run(
    code,
    timeout=10,
    allow_network=False,
    allow_processes=False,
    max_output=MAX_OUTPUT,
    max_error=MAX_ERROR,
):
    """Запускает код и возвращает JSON: {"ok": bool, "output": str, "error": str}."""
    if not isinstance(code, str) or not code.strip():
        return json.dumps(
            {"ok": False, "output": "", "error": "Пустой код."},
            ensure_ascii=False,
        )
    try:
        seconds = max(1.0, min(float(timeout), 300.0))
    except (TypeError, ValueError):
        seconds = 10.0
    try:
        output_limit = max(500, min(int(max_output), 200000))
    except (TypeError, ValueError):
        output_limit = MAX_OUTPUT
    try:
        error_limit = max(500, min(int(max_error), 50000))
    except (TypeError, ValueError):
        error_limit = MAX_ERROR
    _apply_policy(bool(allow_network), bool(allow_processes))
    try:
        ok, text = _run_code(code, seconds, output_limit, error_limit)
        if ok:
            return json.dumps(
                {"ok": True, "output": text, "error": ""},
                ensure_ascii=False,
            )
        return json.dumps(
            {"ok": False, "output": "", "error": text},
            ensure_ascii=False,
        )
    except BaseException as error:
        return json.dumps(
            {"ok": False, "output": "", "error": str(error)[:error_limit]},
            ensure_ascii=False,
        )
