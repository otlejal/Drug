"""Выполнение пользовательского Python для инструмента python_exec.

Это не граница безопасности уровня ОС: код работает в процессе приложения.
Мягкие ограничения: нет сети и запуска процессов, таймаут по строкам,
лимит вывода. Код должен быть доверенным.
"""

import io
import json
import os
import sys
import time
import traceback

MAX_OUTPUT = 16000
MAX_ERROR = 4000

_BLOCKED_MODULES = {
    "socket", "_socket", "ssl", "http", "urllib", "ftplib", "smtplib",
    "telnetlib", "xmlrpc", "subprocess", "ctypes", "multiprocessing",
    "asyncio", "selectors", "webbrowser",
}


class _ImportBlocker:
    def find_spec(self, fullname, path=None, target=None):
        root = fullname.split(".")[0]
        if root in _BLOCKED_MODULES:
            raise ImportError(
                "Модуль %s отключён в песочнице «Друга»: сеть и процессы недоступны."
                % fullname
            )
        return None


def _install_blocker():
    if not any(isinstance(finder, _ImportBlocker) for finder in sys.meta_path):
        sys.meta_path.insert(0, _ImportBlocker())
    for name in list(sys.modules):
        if name.split(".")[0] in _BLOCKED_MODULES:
            sys.modules.pop(name, None)


def _blocked_call(*args, **kwargs):
    raise PermissionError("Запуск процессов и системных команд отключён в песочнице.")


def _harden_os():
    for name in (
        "system", "popen", "fork", "forkpty",
        "execv", "execve", "execvp", "execvpe", "execl", "execle", "execlp", "execlpe",
        "spawnv", "spawnve", "spawnvp", "spawnvpe", "spawnl", "spawnle", "spawnlp", "spawnlpe",
        "posix_spawn", "posix_spawnp",
    ):
        if hasattr(os, name):
            setattr(os, name, _blocked_call)


_install_blocker()
_harden_os()


def _run_code(code, timeout):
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
        return True, buffer.getvalue()[:MAX_OUTPUT]
    except BaseException as error:
        partial = buffer.getvalue()[-2000:]
        details = traceback.format_exc()[-MAX_ERROR:]
        message = str(error) or error.__class__.__name__
        if partial.strip():
            message += "\n\nВывод до ошибки:\n" + partial
        return False, message + "\n\n" + details
    finally:
        sys.settrace(None)
        sys.stdout, sys.stderr = old_stdout, old_stderr


def run(code, timeout=10):
    """Запускает код и возвращает JSON: {"ok": bool, "output": str, "error": str}."""
    if not isinstance(code, str) or not code.strip():
        return json.dumps(
            {"ok": False, "output": "", "error": "Пустой код."},
            ensure_ascii=False,
        )
    try:
        seconds = max(1.0, min(float(timeout), 60.0))
    except (TypeError, ValueError):
        seconds = 10.0
    try:
        ok, text = _run_code(code, seconds)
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
            {"ok": False, "output": "", "error": str(error)[:MAX_ERROR]},
            ensure_ascii=False,
        )
