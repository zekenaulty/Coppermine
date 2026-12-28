"""Passive sampler of the isolated QA client's own Xvfb window. No input or game modifications."""
import ctypes as ct
from hashlib import sha256
import os
import subprocess
import threading
import time

from PIL import Image


class XIm(ct.Structure):
    # The prefix through bits_per_pixel of Xlib's XImage.
    _fields_ = [
        ("w", ct.c_int), ("h", ct.c_int), ("xoffset", ct.c_int),
        ("format", ct.c_int), ("data", ct.c_void_p), ("byte_order", ct.c_int),
        ("unit", ct.c_int), ("order", ct.c_int), ("pad", ct.c_int),
        ("depth", ct.c_int), ("stride", ct.c_int), ("bits", ct.c_int),
    ]


X = ct.CDLL("libX11.so.6")
X.XOpenDisplay.argtypes = [ct.c_char_p]
X.XOpenDisplay.restype = ct.c_void_p
X.XCloseDisplay.argtypes = [ct.c_void_p]
X.XCloseDisplay.restype = ct.c_int
X.XGetImage.argtypes = [ct.c_void_p, ct.c_ulong, ct.c_int, ct.c_int,
                       ct.c_uint, ct.c_uint, ct.c_ulong, ct.c_int]
X.XGetImage.restype = ct.POINTER(XIm)
X.XDestroyImage.argtypes = [ct.POINTER(XIm)]
X.XDestroyImage.restype = ct.c_int


class Watch:
    """Two client slots sampled from the private display. No key events, screen requests or simulation pauses."""
    def __init__(self, window, points, folder):
        geom = subprocess.check_output(['xwininfo','-root','-tree'], text=True)
        w,h = window['width'],window['height']
        token = f'{w}x{h}+'
        hits = [line.split()[0] for line in geom.splitlines() if 'Minecraft' in line and token in line]
        if len(hits) != 1:
            raise RuntimeError('expected one Minecraft window on the private display')
        self.win = int(hits[0],16)
        self.width = w//window['gui_width'] if w%window['gui_width']==0 else int(window['gui_scale'])
        self.coords = [(round(x*w/window['gui_width']),round(y*h/window['gui_height'])) for x,y in points]
        self.samples = []
        self.raw = {}
        self.active = True
        self.folder = folder
        self.error = None
        self.thread = threading.Thread(target=self.loop,daemon=True)

    def read(self, d, left, top, width, height):
        img = X.XGetImage(d, self.win, left, top, width, height, 0xffffffff, 2)
        if not img:
            raise RuntimeError('cannot sample slot')
        try:
            if img.contents.stride != width * 4 or img.contents.bits != 32:
                raise RuntimeError('expected 32-bit Xvfb pixels')
            return ct.string_at(img.contents.data, width * height * 4)
        finally:
            X.XDestroyImage(img)

    def capture(self, d, side):
        for x, y in self.coords:
            yield self.read(d, x - side // 2, y - side // 2, side, side)

    def loop(self):
        d = X.XOpenDisplay(os.environ['DISPLAY'].encode())
        try:
            if not d:
                raise RuntimeError('cannot open QA display')
            side = self.width*14
            while self.active:
                start = time.monotonic_ns()
                pair = []
                for buf in self.capture(d, side):
                    key = sha256(buf).hexdigest()[:12]
                    self.raw[key] = buf
                    pair.append(key)
                self.samples.append([start,time.monotonic_ns(),*pair])
                time.sleep(max(0.002,0.012-(time.monotonic_ns()-start)/1e9))
        except Exception as e:
            self.error=e
        finally:
            if d:
                X.XCloseDisplay(d)

    def __enter__(self):
        self.thread.start()
        time.sleep(.2)
        return self

    def __exit__(self,*exc):
        self.active=False
        self.thread.join()
        if self.error:
            raise self.error
        assert self.samples
        self.folder.mkdir(exist_ok=True)
        side = self.width*14
        for k,raw in self.raw.items():
            path = self.folder/(k+'.png')
            if not path.exists():
                Image.frombytes('RGB',(side,side),raw,'raw','BGRX').save(path)

    def rows(self,zero):
        return [[round((a-zero)/1e6,2),round((b-zero)/1e6,2),x,y] for a,b,x,y in self.samples]


class JointWatch(Watch):
    """Additional control. Get both cells from the same X image response."""

    def capture(self, d, side):
        xs, ys = zip(*self.coords)
        width, height = max(xs) - min(xs) + side, max(ys) - min(ys) + side
        image = self.read(d, min(xs) - side // 2, min(ys) - side // 2, width, height)
        for x, y in self.coords:
            first = ((y - min(ys)) * width + x - min(xs)) * 4
            yield b''.join(image[start:start + side * 4]
                           for start in range(first, first + side * width * 4, width * 4))
