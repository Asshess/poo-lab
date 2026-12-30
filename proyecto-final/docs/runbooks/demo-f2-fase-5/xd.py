#!/usr/bin/env python3
"""Driver de teclas + foco para Xvfb (sin xdotool).

Modos:
    windows                       lista ids + titulos
    key <wid> <tecla> <ms> [n]    foco + n pulsaciones (press, espera ms, release)
    down <wid> <tecla>            foco + press (queda sostenida hasta `up`)
    up <wid> <tecla>              release
    focus <wid>                   solo foco

Teclas: a s d w j k r  up down left right  enter return esc space

La ventana de las capturas sale de `windows` (titulo "Crystal Heist").
"""
import ctypes
import ctypes.util
import os
import sys
import time

X11 = ctypes.CDLL(ctypes.util.find_library("X11"))
XTST = ctypes.CDLL(ctypes.util.find_library("Xtst"))

X11.XOpenDisplay.argtypes = [ctypes.c_char_p]
X11.XOpenDisplay.restype = ctypes.c_void_p
X11.XCloseDisplay.argtypes = [ctypes.c_void_p]
X11.XRootWindow.argtypes = [ctypes.c_void_p, ctypes.c_int]
X11.XRootWindow.restype = ctypes.c_ulong
X11.XSetInputFocus.argtypes = [
    ctypes.c_void_p, ctypes.c_ulong, ctypes.c_int, ctypes.c_ulong]
X11.XSetInputFocus.restype = ctypes.c_int
X11.XFlush.argtypes = [ctypes.c_void_p]
X11.XFlush.restype = ctypes.c_int
X11.XSync.argtypes = [ctypes.c_void_p, ctypes.c_int]
X11.XSync.restype = ctypes.c_int
X11.XStringToKeysym.argtypes = [ctypes.c_char_p]
X11.XStringToKeysym.restype = ctypes.c_ulong
X11.XKeysymToKeycode.argtypes = [ctypes.c_void_p, ctypes.c_ulong]
X11.XKeysymToKeycode.restype = ctypes.c_uint
X11.XQueryTree.argtypes = [
    ctypes.c_void_p, ctypes.c_ulong,
    ctypes.POINTER(ctypes.c_ulong), ctypes.POINTER(ctypes.c_ulong),
    ctypes.POINTER(ctypes.POINTER(ctypes.c_ulong)),
    ctypes.POINTER(ctypes.c_uint)]
X11.XQueryTree.restype = ctypes.c_int
X11.XFree.argtypes = [ctypes.c_void_p]
X11.XFree.restype = ctypes.c_int
X11.XFetchName.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.POINTER(ctypes.c_char_p)]
X11.XFetchName.restype = ctypes.c_int
X11.XMoveWindow.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.c_int, ctypes.c_int]
X11.XMoveWindow.restype = ctypes.c_int
X11.XRaiseWindow.argtypes = [ctypes.c_void_p, ctypes.c_ulong]
X11.XRaiseWindow.restype = ctypes.c_int

XTST.XTestFakeKeyEvent.argtypes = [
    ctypes.c_void_p, ctypes.c_uint, ctypes.c_int, ctypes.c_uint]
XTST.XTestFakeKeyEvent.restype = ctypes.c_int

# Las ventanas pueden desaparecer entre XQueryTree y XFetchName: ignorar
# errores de protocolo en vez de que Xlib aborte el proceso.
_ERROR_HANDLER = ctypes.CFUNCTYPE(ctypes.c_int, ctypes.c_void_p, ctypes.c_void_p)
_X11_ERROR_HANDLER = _ERROR_HANDLER(lambda display, event: 0)
X11.XSetErrorHandler.argtypes = [_ERROR_HANDLER]
X11.XSetErrorHandler.restype = ctypes.c_void_p
X11.XSetErrorHandler(_X11_ERROR_HANDLER)

KEYSYM = {
    "a": 0x61, "s": 0x73, "d": 0x64, "w": 0x77, "j": 0x6A, "k": 0x6B,
    "r": 0x72, "m": 0x6D, "n": 0x6E, "q": 0x71, "e": 0x65, "f": 0x66,
    "0": 0x30, "1": 0x31, "2": 0x32, "3": 0x33, "4": 0x34,
    "5": 0x35, "6": 0x36, "7": 0x37, "8": 0x38, "9": 0x39,
    "up": 0xFF52, "down": 0xFF54, "left": 0xFF51, "right": 0xFF53,
    "enter": 0xFF0D, "return": 0xFF0D, "kpenter": 0xFF8D,
    "esc": 0xFF1B, "escape": 0xFF1B, "space": 0x20,
    "tab": 0xFF09, "backspace": 0xFF08, "delete": 0xFFFF,
    "period": 0x2E, "dot": 0x2E, "minus": 0x2D, "slash": 0x2F,
}


def parse_wid(s):
    s = s.strip()
    return int(s, 16) if s.lower().startswith("0x") else int(s, 0)


def keycode(disp, name):
    ks = KEYSYM.get(name.lower())
    if ks is None:
        ks = X11.XStringToKeysym(name.encode())
    kc = X11.XKeysymToKeycode(disp, ks)
    if not kc:
        sys.exit(f"tecla desconocida: {name}")
    return kc


def focus(disp, wid):
    # RevertToPointerRoot, CurrentTime=0 (un time explicito antiguo hace que
    # el servidor X ignore la peticion: "earlier than the last-focus-change
    # time").
    X11.XSetInputFocus(disp, wid, 1, 0)
    X11.XSync(disp, 0)
    time.sleep(0.25)


def press(disp, name):
    XTST.XTestFakeKeyEvent(disp, keycode(disp, name), 1, 0)
    X11.XSync(disp, 0)


def release(disp, name):
    XTST.XTestFakeKeyEvent(disp, keycode(disp, name), 0, 0)
    X11.XSync(disp, 0)


def open_display():
    name = os.environ.get("DISPLAY", ":95").encode()
    disp = X11.XOpenDisplay(name)
    if not disp:
        sys.exit(f"no se pudo abrir el display {name.decode()}")
    return disp


def windows(disp):
    root = X11.XRootWindow(disp, 0)
    root_ret = ctypes.c_ulong()
    parent_ret = ctypes.c_ulong()
    children = ctypes.POINTER(ctypes.c_ulong)()
    nch = ctypes.c_uint(0)
    if not X11.XQueryTree(disp, root, ctypes.byref(root_ret),
                          ctypes.byref(parent_ret), ctypes.byref(children),
                          ctypes.byref(nch)):
        sys.exit("XQueryTree fallo")
    out = []
    for i in range(nch.value):
        wid = children[i]
        name = ctypes.c_char_p()
        if X11.XFetchName(disp, wid, ctypes.byref(name)) and name.value:
            out.append((wid, name.value.decode(errors="replace")))
    if children:
        X11.XFree(children)
    return out


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    cmd = sys.argv[1]
    disp = open_display()
    try:
        if cmd == "windows":
            for wid, name in windows(disp):
                print(f"  0x{wid:x}  {name}")
        elif cmd == "key":
            wid = parse_wid(sys.argv[2])
            key = sys.argv[3]
            ms = int(sys.argv[4]) if len(sys.argv) > 4 else 60
            n = int(sys.argv[5]) if len(sys.argv) > 5 else 1
            focus(disp, wid)
            for _ in range(n):
                press(disp, key)
                time.sleep(ms / 1000.0)
                release(disp, key)
                time.sleep(0.05)
        elif cmd == "down":
            focus(disp, parse_wid(sys.argv[2]))
            press(disp, sys.argv[3])
            print(f"DOWN {sys.argv[3]}")
        elif cmd == "up":
            focus(disp, parse_wid(sys.argv[2]))
            release(disp, sys.argv[3])
            print(f"UP {sys.argv[3]}")
        elif cmd == "focus":
            focus(disp, parse_wid(sys.argv[2]))
        elif cmd == "place":
            wid = parse_wid(sys.argv[2])
            X11.XMoveWindow(disp, wid, int(sys.argv[3]), int(sys.argv[4]))
            X11.XRaiseWindow(disp, wid)
            X11.XSync(disp, 0)
        elif cmd == "raise":
            wid = parse_wid(sys.argv[2])
            X11.XRaiseWindow(disp, wid)
            X11.XSync(disp, 0)
        else:
            sys.exit(__doc__)
    finally:
        X11.XCloseDisplay(disp)


if __name__ == "__main__":
    main()
