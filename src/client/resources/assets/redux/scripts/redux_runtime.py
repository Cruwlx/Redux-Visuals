# -*- coding: utf-8 -*-
import ast
import colorsys
import io
import json
import math
import sys
import traceback

try:
    sys.stdin.reconfigure(encoding="utf-8", errors="replace")
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
except Exception:
    pass

_REAL_STDOUT = sys.stdout
_REAL_STDERR = sys.stderr


def _clamp_byte(v):
    iv = int(round(v))
    if iv < 0:
        return 0
    if iv > 255:
        return 255
    return iv


def rgba(r, g, b, a=255):
    if isinstance(a, float) and 0.0 <= a <= 1.0:
        ai = _clamp_byte(a * 255.0)
    else:
        ai = _clamp_byte(a)
    return ((ai << 24) | (_clamp_byte(r) << 16) | (_clamp_byte(g) << 8) | _clamp_byte(b)) & 0xFFFFFFFF


def rgb(r, g, b):
    return rgba(r, g, b, 255)


def argb(a, r, g, b):
    return rgba(r, g, b, a)


def hex_color(value, alpha=None):
    s = str(value).strip()
    if s.startswith("#"):
        s = s[1:]
    elif s.lower().startswith("0x"):
        s = s[2:]
    if len(s) in (3, 4):
        s = "".join(ch * 2 for ch in s)
    if len(s) == 6:
        r = int(s[0:2], 16)
        g = int(s[2:4], 16)
        b = int(s[4:6], 16)
        a = 255 if alpha is None else (int(round(alpha * 255.0)) if isinstance(alpha, float) and alpha <= 1.0 else int(alpha))
        return rgba(r, g, b, a)
    if len(s) == 8:
        r = int(s[0:2], 16)
        g = int(s[2:4], 16)
        b = int(s[4:6], 16)
        a = int(s[6:8], 16) if alpha is None else (int(round(alpha * 255.0)) if isinstance(alpha, float) and alpha <= 1.0 else int(alpha))
        return rgba(r, g, b, a)
    return 0xFFFFFFFF


def hsb(h, s, b, a=1.0):
    r, g, bl = colorsys.hsv_to_rgb(h % 1.0, max(0.0, min(1.0, s)), max(0.0, min(1.0, b)))
    return rgba(r * 255.0, g * 255.0, bl * 255.0, a)


def _parse_color(c):
    if c is None:
        return 0xFFFFFFFF
    if isinstance(c, int):
        return c & 0xFFFFFFFF
    if isinstance(c, str):
        return hex_color(c)
    if isinstance(c, (tuple, list)):
        if len(c) == 3:
            return rgb(c[0], c[1], c[2])
        if len(c) >= 4:
            return rgba(c[0], c[1], c[2], c[3])
    return 0xFFFFFFFF


def _signed_i32(v):
    v = int(v) & 0xFFFFFFFF
    return v - 0x100000000 if v >= 0x80000000 else v


def with_alpha(color, alpha):
    c = _parse_color(color)
    if isinstance(alpha, float) and 0.0 <= alpha <= 1.0:
        ai = _clamp_byte(alpha * 255.0)
    else:
        ai = _clamp_byte(alpha)
    return ((ai << 24) | (c & 0x00FFFFFF)) & 0xFFFFFFFF


def lerp_color(c1, c2, t):
    a = _parse_color(c1)
    b = _parse_color(c2)
    t = max(0.0, min(1.0, float(t)))
    aa, ar, ag, ab = (a >> 24) & 0xFF, (a >> 16) & 0xFF, (a >> 8) & 0xFF, a & 0xFF
    ba, br, bg, bb = (b >> 24) & 0xFF, (b >> 16) & 0xFF, (b >> 8) & 0xFF, b & 0xFF
    return rgba(
        ar + (br - ar) * t,
        ag + (bg - ag) * t,
        ab + (bb - ab) * t,
        aa + (ba - aa) * t,
    )


def _mat4_mul_vec4(m, x, y, z, w):
    # Column-major JOML Matrix4f
    rx = m[0] * x + m[4] * y + m[8] * z + m[12] * w
    ry = m[1] * x + m[5] * y + m[9] * z + m[13] * w
    rz = m[2] * x + m[6] * y + m[10] * z + m[14] * w
    rw = m[3] * x + m[7] * y + m[11] * z + m[15] * w
    return rx, ry, rz, rw


class _AttrDict(dict):
    def __getattr__(self, name):
        try:
            return self[name]
        except KeyError:
            raise AttributeError(name)

    def __setattr__(self, name, value):
        self[name] = value


def _wrap_obj(obj):
    if isinstance(obj, dict):
        return _AttrDict({k: _wrap_obj(v) for k, v in obj.items()})
    if isinstance(obj, list):
        return [_wrap_obj(v) for v in obj]
    return obj


_DEFAULT_PLAYER = _AttrDict(
    name="",
    x=0.0, y=0.0, z=0.0,
    vx=0.0, vy=0.0, vz=0.0,
    yaw=0.0, pitch=0.0,
    health=20.0, max_health=20.0,
    hunger=20,
    on_ground=False, sprinting=False, sneaking=False,
    hurt_time=0,
    item="",
)

_DEFAULT_CAMERA = _AttrDict(
    x=0.0, y=0.0, z=0.0,
    yaw=0.0, pitch=0.0,
    partial_ticks=1.0,
    view_matrix=None,
    proj_matrix=None,
)


def _project_world_to_screen(camera, screen_w, screen_h, wx, wy, wz):
    vm = camera.get("view_matrix")
    pm = camera.get("proj_matrix")
    if not vm or not pm or len(vm) != 16 or len(pm) != 16:
        return None
    dx = float(wx) - float(camera.get("x", 0.0))
    dy = float(wy) - float(camera.get("y", 0.0))
    dz = float(wz) - float(camera.get("z", 0.0))
    vx, vy, vz, vw = _mat4_mul_vec4(vm, dx, dy, dz, 1.0)
    cx, cy, cz, cw = _mat4_mul_vec4(pm, vx, vy, vz, vw)
    if cw <= 0.001:
        return None
    ndc_x = cx / cw
    ndc_y = cy / cw
    if ndc_x < -1.5 or ndc_x > 1.5 or ndc_y < -1.5 or ndc_y > 1.5:
        return None
    sx = (ndc_x * 0.5 + 0.5) * float(screen_w)
    sy = (1.0 - (ndc_y * 0.5 + 0.5)) * float(screen_h)
    return (sx, sy)


class ScriptContext:
    def __init__(self, state, actions, script_settings=None):
        self._actions = actions
        self.time = float(state.get("time", 0.0))
        self.dt = float(state.get("dt", 0.016))
        self.partial_ticks = float(state.get("partial_ticks", 1.0))
        self.fps = int(state.get("fps", 0))
        self.screen_w = float(state.get("screen_w", 0.0))
        self.screen_h = float(state.get("screen_h", 0.0))
        self.in_world = bool(state.get("in_world", False))
        self.gui_open = bool(state.get("gui_open", False))
        self.server = str(state.get("server", ""))
        self.accent = int(state.get("accent", 0xFF5C76FF)) & 0xFFFFFFFF
        self.secondary = int(state.get("secondary", 0xFFF5F8FF)) & 0xFFFFFFFF

        raw_player = state.get("player")
        self.player = _wrap_obj(raw_player) if isinstance(raw_player, dict) else _DEFAULT_PLAYER

        raw_camera = state.get("camera")
        self.camera = _wrap_obj(raw_camera) if isinstance(raw_camera, dict) else _DEFAULT_CAMERA

        raw_entities = state.get("entities")
        self.entities = [_wrap_obj(e) for e in raw_entities] if isinstance(raw_entities, list) else []

        raw_hit = state.get("crosshair")
        self.crosshair = _wrap_obj(raw_hit) if isinstance(raw_hit, dict) else _AttrDict(hit_type="none", x=0.0, y=0.0, z=0.0)

        self.settings = _AttrDict(script_settings) if isinstance(script_settings, dict) else _AttrDict()

    def setting(self, name, default=None):
        return self.settings.get(name, default)

    def chat(self, message):
        self._actions.append(["chat", str(message)])

    def notify(self, message):
        self._actions.append(["notify", str(message)])

    def log(self, message):
        self._actions.append(["log", str(message)])

    def sound(self, pitch=1.0):
        self._actions.append(["sound", float(pitch)])

    def world_to_screen(self, x, y, z):
        return _project_world_to_screen(self.camera, self.screen_w, self.screen_h, x, y, z)


class Render2D:
    def __init__(self, cmds, ctx):
        self._cmds = cmds
        self._ctx = ctx
        self.width = ctx.screen_w
        self.height = ctx.screen_h

    def rect(self, x, y, w, h, color=0xFFFFFFFF):
        self._cmds.append(["r", float(x), float(y), float(w), float(h), _signed_i32(_parse_color(color))])

    def rounded_rect(self, x, y, w, h, radius=4.0, color=0xFFFFFFFF):
        self._cmds.append(["rr", float(x), float(y), float(w), float(h), float(radius), _signed_i32(_parse_color(color))])

    def rounded_rect_corners(self, x, y, w, h, tl, tr, br, bl, color=0xFFFFFFFF):
        self._cmds.append(["rrc", float(x), float(y), float(w), float(h), float(tl), float(tr), float(br), float(bl), _signed_i32(_parse_color(color))])

    def gradient_rect(self, x, y, w, h, radius=0.0, c1=0xFFFFFFFF, c2=0xFF5C76FF, horizontal=False):
        self._cmds.append(["gr", float(x), float(y), float(w), float(h), float(radius), _signed_i32(_parse_color(c1)), _signed_i32(_parse_color(c2)), 1 if horizontal else 0])

    def gradient_rect_4(self, x, y, w, h, radius, tl, tr, br, bl):
        self._cmds.append([
            "gr4", float(x), float(y), float(w), float(h), float(radius),
            _signed_i32(_parse_color(tl)), _signed_i32(_parse_color(tr)),
            _signed_i32(_parse_color(br)), _signed_i32(_parse_color(bl)),
        ])

    def outline(self, x, y, w, h, thickness=1.0, color=0xFFFFFFFF):
        self._cmds.append(["o", float(x), float(y), float(w), float(h), float(thickness), _signed_i32(_parse_color(color))])

    def rounded_outline(self, x, y, w, h, radius=4.0, thickness=1.0, color=0xFFFFFFFF):
        self._cmds.append(["ro", float(x), float(y), float(w), float(h), float(radius), float(thickness), _signed_i32(_parse_color(color))])

    def circle(self, cx, cy, radius, color=0xFFFFFFFF):
        self._cmds.append(["c", float(cx), float(cy), float(radius), _signed_i32(_parse_color(color))])

    def circle_outline(self, cx, cy, radius, thickness=1.0, color=0xFFFFFFFF):
        self._cmds.append(["co", float(cx), float(cy), float(radius), float(thickness), _signed_i32(_parse_color(color))])

    def arc(self, cx, cy, radius, thickness=2.0, progress=1.0, color=0xFFFFFFFF):
        self._cmds.append(["a", float(cx), float(cy), float(radius), float(thickness), float(progress), _signed_i32(_parse_color(color))])

    def line(self, x1, y1, x2, y2, thickness=1.0, color=0xFFFFFFFF):
        self._cmds.append(["l", float(x1), float(y1), float(x2), float(y2), float(thickness), _signed_i32(_parse_color(color))])

    def blur(self, x, y, w, h, radius=6.0, strength=4, tint=0x780E1018):
        self._cmds.append(["b", float(x), float(y), float(w), float(h), float(radius), int(strength), _signed_i32(_parse_color(tint))])

    def glass(self, x, y, w, h, radius=6.0, alpha=1.0):
        self._cmds.append(["gl", float(x), float(y), float(w), float(h), float(radius), float(alpha)])

    def shadow(self, x, y, w, h, radius=6.0, blur=10.0, color=0x80000000, spread=0.0, ox=0.0, oy=0.0):
        self._cmds.append(["sh", float(x), float(y), float(w), float(h), float(radius), float(blur), _signed_i32(_parse_color(color)), float(spread), float(ox), float(oy)])

    def text(self, text, x, y, size=9.0, color=0xFFFFFFFF, font="medium", align="left", valign="top", alpha=1.0):
        self._cmds.append(["t", str(text), float(x), float(y), float(size), _signed_i32(_parse_color(color)), str(font), str(align), str(valign), float(alpha)])

    def text_centered(self, text, cx, cy, size=9.0, color=0xFFFFFFFF, font="medium"):
        self.text(text, cx, cy, size=size, color=color, font=font, align="center", valign="middle")

    def text_gradient(self, text, x, y, size=9.0, c1=0xFFFFFFFF, c2=0xFF5C76FF, horizontal=True, font="medium", align="left", valign="top"):
        self._cmds.append(["tg", str(text), float(x), float(y), float(size), _signed_i32(_parse_color(c1)), _signed_i32(_parse_color(c2)), 1 if horizontal else 0, str(font), str(align), str(valign)])

    def head(self, x, y, size, radius=4.0):
        self._cmds.append(["hd", float(x), float(y), float(size), float(radius)])

    def push_scissor(self, x, y, w, h):
        self._cmds.append(["sc", float(x), float(y), float(w), float(h)])

    def pop_scissor(self):
        self._cmds.append(["scp"])

    def text_width(self, text, size=9.0):
        # Fast approximate MSDF width for layout without round-trip
        s = str(text)
        total = 0.0
        for ch in s:
            if ch in "il.,:;!|' ":
                total += 0.28
            elif ch in "mwMW@%":
                total += 0.72
            else:
                total += 0.52
        return total * float(size)

    def text_height(self, size=9.0):
        return float(size) * 1.15

    def world_to_screen(self, x, y, z):
        return _project_world_to_screen(self._ctx.camera, self.width, self.height, x, y, z)

    def text_3d(self, text, x, y, z, size=8.0, color=0xFFFFFFFF, font="medium", bg_color=None, pad=3.0, radius=3.0):
        pos = self.world_to_screen(x, y, z)
        if pos is None:
            return False
        sx, sy = pos
        if bg_color is not None:
            tw = self.text_width(text, size)
            th = self.text_height(size)
            self.rounded_rect(sx - tw * 0.5 - pad, sy - th * 0.5 - pad * 0.5, tw + pad * 2.0, th + pad, radius, bg_color)
        self.text_centered(text, sx, sy, size=size, color=color, font=font)
        return True


class Render3D:
    def __init__(self, cmds):
        self._cmds = cmds

    def line(self, x1, y1, z1, x2, y2, z2, color=0xFFFFFFFF, width=1.5, additive=False):
        c = _signed_i32(_parse_color(color))
        self._cmds.append(["l", float(x1), float(y1), float(z1), float(x2), float(y2), float(z2), c, c, float(width), 1 if additive else 0])

    def line_gradient(self, x1, y1, z1, x2, y2, z2, c1, c2, width=1.5, additive=False):
        self._cmds.append(["l", float(x1), float(y1), float(z1), float(x2), float(y2), float(z2), _signed_i32(_parse_color(c1)), _signed_i32(_parse_color(c2)), float(width), 1 if additive else 0])

    def box(self, min_x, min_y, min_z, max_x, max_y, max_z, fill_color=0x335C76FF, outline_color=0xFF5C76FF, width=1.5, additive=False):
        self._cmds.append([
            "bx",
            float(min_x), float(min_y), float(min_z),
            float(max_x), float(max_y), float(max_z),
            _signed_i32(_parse_color(fill_color)),
            _signed_i32(_parse_color(outline_color)),
            float(width),
            1 if additive else 0,
        ])

    def filled_box(self, min_x, min_y, min_z, max_x, max_y, max_z, color=0x445C76FF, additive=False):
        self._cmds.append([
            "fb",
            float(min_x), float(min_y), float(min_z),
            float(max_x), float(max_y), float(max_z),
            _signed_i32(_parse_color(color)),
            1 if additive else 0,
        ])

    def box_outline(self, min_x, min_y, min_z, max_x, max_y, max_z, color=0xFFFFFFFF, width=1.5, additive=False):
        self._cmds.append([
            "bo",
            float(min_x), float(min_y), float(min_z),
            float(max_x), float(max_y), float(max_z),
            _signed_i32(_parse_color(color)),
            float(width),
            1 if additive else 0,
        ])

    def block_box(self, bx, by, bz, fill_color=0x335C76FF, outline_color=0xFF5C76FF, width=1.5, expand=0.0, additive=False):
        x0 = math.floor(bx) - float(expand)
        y0 = math.floor(by) - float(expand)
        z0 = math.floor(bz) - float(expand)
        x1 = x0 + 1.0 + float(expand) * 2.0
        y1 = y0 + 1.0 + float(expand) * 2.0
        z1 = z0 + 1.0 + float(expand) * 2.0
        self.box(x0, y0, z0, x1, y1, z1, fill_color, outline_color, width, additive)

    def triangle(self, x1, y1, z1, x2, y2, z2, x3, y3, z3, c1, c2=None, c3=None, additive=False):
        sc1 = _signed_i32(_parse_color(c1))
        sc2 = sc1 if c2 is None else _signed_i32(_parse_color(c2))
        sc3 = sc1 if c3 is None else _signed_i32(_parse_color(c3))
        self._cmds.append([
            "tr",
            float(x1), float(y1), float(z1),
            float(x2), float(y2), float(z2),
            float(x3), float(y3), float(z3),
            sc1, sc2, sc3,
            1 if additive else 0,
        ])

    def quad(self, x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, c1, c2=None, c3=None, c4=None, additive=False):
        sc1 = _signed_i32(_parse_color(c1))
        sc2 = sc1 if c2 is None else _signed_i32(_parse_color(c2))
        sc3 = sc1 if c3 is None else _signed_i32(_parse_color(c3))
        sc4 = sc1 if c4 is None else _signed_i32(_parse_color(c4))
        self._cmds.append([
            "q",
            float(x1), float(y1), float(z1),
            float(x2), float(y2), float(z2),
            float(x3), float(y3), float(z3),
            float(x4), float(y4), float(z4),
            sc1, sc2, sc3, sc4,
            1 if additive else 0,
        ])

    def circle(self, cx, cy, cz, radius, color=0xFFFFFFFF, nx=0.0, ny=1.0, nz=0.0, segments=32, width=1.5, additive=False):
        self._cmds.append([
            "ci",
            float(cx), float(cy), float(cz),
            float(nx), float(ny), float(nz),
            float(radius), int(segments),
            _signed_i32(_parse_color(color)),
            float(width),
            1 if additive else 0,
        ])

    def filled_circle(self, cx, cy, cz, radius, center_color, edge_color=None, nx=0.0, ny=1.0, nz=0.0, segments=32, additive=False):
        cc = _signed_i32(_parse_color(center_color))
        ec = cc if edge_color is None else _signed_i32(_parse_color(edge_color))
        self._cmds.append([
            "fc",
            float(cx), float(cy), float(cz),
            float(nx), float(ny), float(nz),
            float(radius), int(segments),
            cc, ec,
            1 if additive else 0,
        ])

    def ring(self, cx, cy, cz, inner_r, outer_r, inner_color, outer_color=None, nx=0.0, ny=1.0, nz=0.0, segments=32, additive=False):
        ic = _signed_i32(_parse_color(inner_color))
        oc = ic if outer_color is None else _signed_i32(_parse_color(outer_color))
        self._cmds.append([
            "rg",
            float(cx), float(cy), float(cz),
            float(nx), float(ny), float(nz),
            float(inner_r), float(outer_r), int(segments),
            ic, oc,
            1 if additive else 0,
        ])

    def sphere(self, cx, cy, cz, radius, color=0xFFFFFFFF, rings=6, segments=24, width=1.0, additive=False):
        r = float(radius)
        c = _parse_color(color)
        rings = max(2, int(rings))
        segments = max(8, int(segments))
        for i in range(1, rings):
            phi = math.pi * (i / rings) - math.pi * 0.5
            rr = r * math.cos(phi)
            yy = float(cy) + r * math.sin(phi)
            self.circle(cx, yy, cz, rr, c, 0.0, 1.0, 0.0, segments, width, additive)
        self.circle(cx, cy, cz, r, c, 1.0, 0.0, 0.0, segments, width, additive)
        self.circle(cx, cy, cz, r, c, 0.0, 0.0, 1.0, segments, width, additive)

    def glow(self, x, y, z, size=0.5, color=0xFFFFFFFF, roll=0.0, additive=True):
        self._cmds.append([
            "gw",
            float(x), float(y), float(z),
            float(size), float(roll),
            _signed_i32(_parse_color(color)),
            1 if additive else 0,
        ])

    def text(self, text, x, y, z, color=0xFFFFFFFF, scale=1.0, shadow=True, see_through=False, background=0):
        # Depth test is permanently enabled for all 3D rendering and cannot be disabled
        if see_through:
            raise ValueError("Отключение depth test (see_through) в 3D-рендере запрещено")
        self._cmds.append([
            "tx",
            str(text),
            float(x), float(y), float(z),
            _signed_i32(_parse_color(color)),
            float(scale),
            1 if shadow else 0,
            0,
            _signed_i32(_parse_color(background)) if background else 0,
        ])


def _format_exc(exc):
    tb = traceback.extract_tb(exc.__traceback__)
    if tb:
        last = tb[-1]
        return f"Line {last.lineno}: {type(exc).__name__}: {exc}"
    return f"{type(exc).__name__}: {exc}"


_SCRIPTS = {}


import builtins as _builtins

_ALLOWED_IMPORTS = frozenset({
    "math",
    "random",
    "colorsys",
    "collections",
    "itertools",
    "functools",
    "dataclasses",
    "enum",
    "typing",
    "statistics",
    "decimal",
    "fractions",
    "re",
    "string",
    "json",
    "copy",
    "heapq",
    "bisect",
    "array",
    "abc",
})

_BLOCKED_TOKENS = (
    "pyautogui",
    "pynput",
    "win32api",
    "win32gui",
    "win32con",
    "SendInput",
    "mouse_event",
    "keybd_event",
    "subprocess",
    "ctypes",
)


def _safe_import(name, globals=None, locals=None, fromlist=(), level=0):
    root = str(name).split(".")[0]
    if level != 0 or root not in _ALLOWED_IMPORTS:
        raise ImportError(f"Модуль '{name}' запрещён правилами Script API (FunTime)")
    return _builtins.__import__(name, globals, locals, fromlist, level)


def _make_safe_builtins():
    denied = {"open", "eval", "exec", "compile", "input", "breakpoint", "__import__"}
    safe = {k: getattr(_builtins, k) for k in dir(_builtins) if k not in denied and not k.startswith("__")}
    safe["__import__"] = _safe_import
    safe["__build_class__"] = _builtins.__build_class__
    return safe


_SAFE_BUILTINS = _make_safe_builtins()


def _check_forbidden_source(code):
    lower = code.lower()
    for tok in _BLOCKED_TOKENS:
        if tok.lower() in lower:
            return f"Использование '{tok}' запрещено правилами Script API (FunTime)"
    return None


def setting_bool(name, default=False):
    return {"type": "bool", "name": str(name), "default": bool(default)}


def setting_slider(name, default, min_val, max_val, step=0.1, suffix=""):
    return {
        "type": "slider",
        "name": str(name),
        "default": float(default),
        "min": float(min_val),
        "max": float(max_val),
        "step": float(step),
        "suffix": str(suffix),
    }


def setting_mode(name, default, modes):
    mlist = [str(m) for m in modes] if modes else [str(default)]
    return {"type": "mode", "name": str(name), "default": str(default), "modes": mlist}


def setting_multi(name, modes, defaults=None):
    mlist = [str(m) for m in modes] if modes else []
    dlist = [str(d) for d in (defaults if defaults is not None else [])]
    return {"type": "multi", "name": str(name), "modes": mlist, "defaults": dlist}


def setting_color(name, default=0xFF5C76FF, use_theme=True):
    return {
        "type": "color",
        "name": str(name),
        "default": _signed_i32(_parse_color(default)),
        "use_theme": bool(use_theme),
    }


def setting_group(name):
    return {"type": "group", "name": str(name)}


def _sanitize_settings(raw_list):
    if not isinstance(raw_list, (list, tuple)):
        return []
    out = []
    seen = set()
    for item in raw_list:
        if not isinstance(item, dict):
            continue
        t = item.get("type")
        name = str(item.get("name", "")).strip()
        if not name or name in seen:
            continue
        if t == "bool":
            out.append({"type": "bool", "name": name, "default": bool(item.get("default", False))})
            seen.add(name)
        elif t == "slider":
            mn = float(item.get("min", 0.0))
            mx = float(item.get("max", mn + 1.0))
            if mx <= mn:
                mx = mn + 1.0
            df = max(mn, min(mx, float(item.get("default", mn))))
            st = max(0.0, float(item.get("step", 0.1)))
            out.append({
                "type": "slider",
                "name": name,
                "default": df,
                "min": mn,
                "max": mx,
                "step": st,
                "suffix": str(item.get("suffix", "")),
            })
            seen.add(name)
        elif t == "mode":
            modes = [str(m) for m in item.get("modes", []) if str(m)]
            if not modes:
                continue
            df = str(item.get("default", modes[0]))
            if df not in modes:
                df = modes[0]
            out.append({"type": "mode", "name": name, "default": df, "modes": modes})
            seen.add(name)
        elif t == "multi":
            modes = [str(m) for m in item.get("modes", []) if str(m)]
            if not modes:
                continue
            defaults = [str(d) for d in item.get("defaults", []) if str(d) in modes]
            out.append({"type": "multi", "name": name, "modes": modes, "defaults": defaults})
            seen.add(name)
        elif t == "color":
            out.append({
                "type": "color",
                "name": name,
                "default": _signed_i32(_parse_color(item.get("default", 0xFF5C76FF))),
                "use_theme": bool(item.get("use_theme", True)),
            })
            seen.add(name)
        elif t == "group":
            out.append({"type": "group", "name": name})
            seen.add(name)
    return out


_AST_HELPERS = {
    "rgb": rgb,
    "rgba": rgba,
    "argb": argb,
    "hex_color": hex_color,
    "hsb": hsb,
    "setting_bool": setting_bool,
    "setting_slider": setting_slider,
    "setting_mode": setting_mode,
    "setting_multi": setting_multi,
    "setting_color": setting_color,
    "setting_group": setting_group,
}


def _eval_ast_expr(node):
    if isinstance(node, ast.Constant):
        return node.value
    if isinstance(node, ast.UnaryOp) and isinstance(node.op, ast.USub):
        val = _eval_ast_expr(node.operand)
        return -val
    if isinstance(node, ast.UnaryOp) and isinstance(node.op, ast.UAdd):
        return _eval_ast_expr(node.operand)
    if isinstance(node, (ast.List, ast.Tuple)):
        return [_eval_ast_expr(elt) for elt in node.elts]
    if isinstance(node, ast.Call) and isinstance(node.func, ast.Name):
        fn = _AST_HELPERS.get(node.func.id)
        if fn is None:
            raise ValueError(f"Unsupported helper: {node.func.id}")
        args = [_eval_ast_expr(a) for a in node.args]
        kwargs = {kw.arg: _eval_ast_expr(kw.value) for kw in node.keywords if kw.arg}
        return fn(*args, **kwargs)
    raise ValueError("Unsupported AST node")


def _inspect_source(code):
    name = ""
    desc = ""
    author = ""
    settings = []
    try:
        tree = ast.parse(code)
    except Exception:
        return name, desc, author, settings
    for stmt in tree.body:
        if not isinstance(stmt, ast.Assign) or len(stmt.targets) != 1:
            continue
        tgt = stmt.targets[0]
        if not isinstance(tgt, ast.Name):
            continue
        try:
            if tgt.id == "NAME":
                v = _eval_ast_expr(stmt.value)
                if isinstance(v, str):
                    name = v
            elif tgt.id == "DESCRIPTION":
                v = _eval_ast_expr(stmt.value)
                if isinstance(v, str):
                    desc = v
            elif tgt.id == "AUTHOR":
                v = _eval_ast_expr(stmt.value)
                if isinstance(v, str):
                    author = v
            elif tgt.id == "SETTINGS":
                v = _eval_ast_expr(stmt.value)
                settings = _sanitize_settings(v)
        except Exception:
            continue
    return name, desc, author, settings


def _make_namespace(script_id):
    return {
        "__name__": f"redux_script_{script_id}",
        "__builtins__": _SAFE_BUILTINS,
        "math": math,
        "rgb": rgb,
        "rgba": rgba,
        "argb": argb,
        "hex_color": hex_color,
        "hsb": hsb,
        "with_alpha": with_alpha,
        "lerp_color": lerp_color,
        "setting_bool": setting_bool,
        "setting_slider": setting_slider,
        "setting_mode": setting_mode,
        "setting_multi": setting_multi,
        "setting_color": setting_color,
        "setting_group": setting_group,
    }


def _call_with_capture(fn, args, actions):
    buf = io.StringIO()
    sys.stdout = buf
    sys.stderr = buf
    try:
        fn(*args)
    finally:
        sys.stdout = _REAL_STDOUT
        sys.stderr = _REAL_STDERR
    out = buf.getvalue()
    if out:
        for line in out.splitlines():
            if line:
                actions.append(["log", line])


def _settings_for(state, sid):
    all_settings = state.get("settings")
    if isinstance(all_settings, dict):
        s = all_settings.get(sid)
        if isinstance(s, dict):
            return {k: (v & 0xFFFFFFFF if isinstance(v, int) and v < 0 else v) for k, v in s.items()}
    return {}


def _handle(req):
    op = req.get("op")
    actions = []
    errors = {}

    if op == "ping":
        return {"id": req["id"], "ok": True, "version": f"{sys.version_info.major}.{sys.version_info.minor}.{sys.version_info.micro}"}

    if op == "inspect":
        code = req.get("code", "")
        name, desc, author, settings = _inspect_source(code)
        return {
            "id": req["id"],
            "ok": True,
            "name": name,
            "description": desc,
            "author": author,
            "settings": settings,
        }

    if op == "load":
        sid = req["script_id"]
        code = req.get("code", "")
        filename = req.get("filename", f"{sid}.py")
        blocked = _check_forbidden_source(code)
        if blocked is not None:
            _SCRIPTS.pop(sid, None)
            return {"id": req["id"], "ok": False, "error": blocked, "actions": actions}
        ns = _make_namespace(sid)
        try:
            compiled = compile(code, filename, "exec")
            buf = io.StringIO()
            sys.stdout = buf
            sys.stderr = buf
            try:
                exec(compiled, ns)
            finally:
                sys.stdout = _REAL_STDOUT
                sys.stderr = _REAL_STDERR
            out = buf.getvalue()
            if out:
                for line in out.splitlines():
                    if line:
                        actions.append(["log", line])
        except Exception as exc:
            _SCRIPTS.pop(sid, None)
            return {"id": req["id"], "ok": False, "error": _format_exc(exc), "actions": actions}

        schema = _sanitize_settings(ns.get("SETTINGS"))
        _SCRIPTS[sid] = ns
        on_enable = ns.get("on_enable")
        if callable(on_enable):
            req_state = req.get("state", {})
            ctx = ScriptContext(req_state, actions, _settings_for(req_state, sid))
            try:
                _call_with_capture(on_enable, (ctx,), actions)
            except Exception as exc:
                _SCRIPTS.pop(sid, None)
                return {"id": req["id"], "ok": False, "error": _format_exc(exc), "actions": actions}

        return {
            "id": req["id"],
            "ok": True,
            "name": str(ns.get("NAME", "")) if "NAME" in ns else "",
            "description": str(ns.get("DESCRIPTION", "")) if "DESCRIPTION" in ns else "",
            "author": str(ns.get("AUTHOR", "")) if "AUTHOR" in ns else "",
            "settings": schema,
            "actions": actions,
        }

    if op == "unload":
        sid = req["script_id"]
        ns = _SCRIPTS.pop(sid, None)
        if ns is not None:
            on_disable = ns.get("on_disable")
            if callable(on_disable):
                req_state = req.get("state", {})
                ctx = ScriptContext(req_state, actions, _settings_for(req_state, sid))
                try:
                    _call_with_capture(on_disable, (ctx,), actions)
                except Exception as exc:
                    errors[sid] = _format_exc(exc)
        return {"id": req["id"], "ok": True, "actions": actions, "errors": errors}

    if op == "tick":
        req_state = req.get("state", {})
        for sid, ns in list(_SCRIPTS.items()):
            fn = ns.get("on_tick")
            if callable(fn):
                ctx = ScriptContext(req_state, actions, _settings_for(req_state, sid))
                try:
                    _call_with_capture(fn, (ctx,), actions)
                except Exception as exc:
                    errors[sid] = _format_exc(exc)
                    _SCRIPTS.pop(sid, None)
        return {"id": req["id"], "ok": True, "actions": actions, "errors": errors}

    if op == "update":
        req_state = req.get("state", {})
        for sid, ns in list(_SCRIPTS.items()):
            fn = ns.get("on_update")
            if callable(fn):
                ctx = ScriptContext(req_state, actions, _settings_for(req_state, sid))
                try:
                    _call_with_capture(fn, (ctx,), actions)
                except Exception as exc:
                    errors[sid] = _format_exc(exc)
                    _SCRIPTS.pop(sid, None)
        return {"id": req["id"], "ok": True, "actions": actions, "errors": errors}

    if op == "attack":
        req_state = req.get("state", {})
        target = _wrap_obj(req.get("target", {}))
        hit_pos = _wrap_obj(req.get("hit_pos", {"x": 0.0, "y": 0.0, "z": 0.0}))
        for sid, ns in list(_SCRIPTS.items()):
            fn = ns.get("on_attack")
            if callable(fn):
                ctx = ScriptContext(req_state, actions, _settings_for(req_state, sid))
                try:
                    _call_with_capture(fn, (target, hit_pos, ctx), actions)
                except Exception as exc:
                    errors[sid] = _format_exc(exc)
                    _SCRIPTS.pop(sid, None)
        return {"id": req["id"], "ok": True, "actions": actions, "errors": errors}

    if op == "render_2d":
        cmds = []
        req_state = req.get("state", {})
        run_upd = bool(req.get("run_update", True))
        for sid, ns in list(_SCRIPTS.items()):
            ctx = ScriptContext(req_state, actions, _settings_for(req_state, sid))
            if run_upd:
                upd = ns.get("on_update")
                if callable(upd):
                    try:
                        _call_with_capture(upd, (ctx,), actions)
                    except Exception as exc:
                        errors[sid] = _format_exc(exc)
                        _SCRIPTS.pop(sid, None)
                        continue
            fn = ns.get("on_render_2d")
            if callable(fn):
                r2d = Render2D(cmds, ctx)
                try:
                    _call_with_capture(fn, (r2d, ctx), actions)
                except Exception as exc:
                    errors[sid] = _format_exc(exc)
                    _SCRIPTS.pop(sid, None)
        return {"id": req["id"], "ok": True, "cmds": cmds, "actions": actions, "errors": errors}

    if op == "render_3d":
        cmds = []
        req_state = req.get("state", {})
        r3d = Render3D(cmds)
        run_upd = bool(req.get("run_update", False))
        for sid, ns in list(_SCRIPTS.items()):
            ctx = ScriptContext(req_state, actions, _settings_for(req_state, sid))
            if run_upd:
                upd = ns.get("on_update")
                if callable(upd):
                    try:
                        _call_with_capture(upd, (ctx,), actions)
                    except Exception as exc:
                        errors[sid] = _format_exc(exc)
                        _SCRIPTS.pop(sid, None)
                        continue
            fn = ns.get("on_render_3d")
            if callable(fn):
                try:
                    _call_with_capture(fn, (r3d, ctx), actions)
                except Exception as exc:
                    errors[sid] = _format_exc(exc)
                    _SCRIPTS.pop(sid, None)
        return {"id": req["id"], "ok": True, "cmds": cmds, "actions": actions, "errors": errors}

    return {"id": req.get("id", -1), "ok": False, "error": f"Unknown op: {op}"}


def main():
    for raw in sys.stdin:
        line = raw.strip()
        if not line:
            continue
        try:
            req = json.loads(line)
        except Exception as exc:
            resp = {"id": -1, "ok": False, "error": f"Bad JSON: {exc}"}
        else:
            try:
                resp = _handle(req)
            except Exception as exc:
                resp = {"id": req.get("id", -1), "ok": False, "error": _format_exc(exc)}
        _REAL_STDOUT.write(json.dumps(resp, separators=(",", ":"), ensure_ascii=False) + "\n")
        _REAL_STDOUT.flush()


if __name__ == "__main__":
    main()
