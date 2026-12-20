# Настройки и примеры

## Настройки (`SETTINGS`)

Объяви список `SETTINGS` на верхнем уровне файла — клиент автоматически построит нативные элементы управления (доступны по **ПКМ** на карточке скрипта, даже если скрипт ещё выключен) и сохранит значения в `redux/scripts/scripts_state.json`.

| Хелпер | Тип значения в `ctx.setting(...)` |
| --- | --- |
| `setting_bool(name, default=False)` | `bool` |
| `setting_slider(name, default, min_val, max_val, step=0.1, suffix="")` | `float` |
| `setting_mode(name, default, modes)` | `str` |
| `setting_multi(name, modes, defaults=None)` | `list[str]` |
| `setting_color(name, default=0xFF5C76FF, use_theme=True)` | `int` (ARGB) |
| `setting_group(name)` | заголовок группы |

## Полный пример: `ChinaHat & Trails`

```python
# @name ChinaHat & Trails
# @desc Светящаяся шляпа и плавный шлейф за игроком
# @author Redux

import math
from collections import deque

SETTINGS = [
    setting_mode("Стиль", "Градиент", ["Градиент", "Радуга", "Моно"]),
    setting_color("Цвет", rgba(127, 147, 255, 255), use_theme=True),
    setting_group("ChinaHat"),
    setting_bool("Шляпа", True),
    setting_slider("Радиус", 0.56, 0.30, 1.00, 0.02),
    setting_slider("Высота", 0.27, 0.12, 0.55, 0.02),
    setting_slider("Прозрачность шляпы", 0.55, 0.05, 1.00, 0.05),
    setting_group("Trails"),
    setting_bool("Шлейф", True),
    setting_slider("Длина", 0.75, 0.25, 2.00, 0.05, "с"),
    setting_slider("Прозрачность шлейфа", 0.58, 0.05, 1.00, 0.05),
]

HAT_SEGMENTS = 64
HAT_OFFSET_Y = 0.04
TRAIL_MAX_POINTS = 480
TRAIL_MIN_DIST_SQR = 0.008 * 0.008

_trail = deque(maxlen=TRAIL_MAX_POINTS)
_time = 0.0
_style = "Градиент"
_accent = 0xFF5C76FF
_secondary = 0xFFF5F8FF
_hat_enabled = True
_hat_radius = 0.56
_hat_height = 0.27
_hat_alpha = 0.55
_trail_enabled = True
_trail_duration = 0.75
_trail_alpha = 0.58
_hat_base_y = 0.0
_hat_tip_y = 0.0
_hat_cx = 0.0
_hat_cz = 0.0
_live_bot_y = 0.0
_live_top_y = 0.0
_has_state = False


def _sample_color(phase, alpha):
    if _style == "Радуга":
        return hsb((_time * 0.35 + phase) % 1.0, 0.72, 1.0, alpha)
    if _style == "Моно":
        return with_alpha(_accent, alpha)
    wave = 0.5 + 0.5 * math.sin((_time * 1.4 + phase) * math.pi * 2.0)
    return with_alpha(lerp_color(_accent, _secondary, wave), alpha)


def _update_trail(ctx):
    p = ctx.player
    now = ctx.time
    bot_y = p.y + 0.06
    top_y = p.y + (1.48 if p.sneaking else 1.76)

    while _trail and (now - _trail[0][4]) > _trail_duration:
        _trail.popleft()

    if _trail:
        lx, lb, lt, lz, _ = _trail[-1]
        dx = p.x - lx
        dy = bot_y - lb
        dz = p.z - lz
        dist_sqr = dx * dx + dy * dy + dz * dz
        if dist_sqr > 36.0:
            _trail.clear()
            _trail.append((p.x, bot_y, top_y, p.z, now))
            return
        if dist_sqr < TRAIL_MIN_DIST_SQR:
            return

    _trail.append((p.x, bot_y, top_y, p.z, now))


def _render_chinahat(r3d):
    cx, cz = _hat_cx, _hat_cz
    base_y, tip_y = _hat_base_y, _hat_tip_y
    radius, alpha = _hat_radius, _hat_alpha

    tip_color = _sample_color(0.0, alpha)
    step = (math.pi * 2.0) / HAT_SEGMENTS
    prev_x, prev_z = cx + radius, cz
    prev_rim = _sample_color(0.0, alpha * 0.85)
    prev_line = _sample_color(0.0, min(1.0, alpha + 0.35))

    for i in range(1, HAT_SEGMENTS + 1):
        frac = i / HAT_SEGMENTS
        ang = i * step
        nx = cx + math.cos(ang) * radius
        nz = cz + math.sin(ang) * radius
        cur_rim = _sample_color(frac, alpha * 0.85)
        cur_line = _sample_color(frac, min(1.0, alpha + 0.35))

        r3d.triangle(cx, tip_y, cz, prev_x, base_y, prev_z, nx, base_y, nz,
                     tip_color, prev_rim, cur_rim, additive=True)
        r3d.line_gradient(prev_x, base_y, prev_z, nx, base_y, nz,
                          prev_line, cur_line, width=2.0, additive=True)
        prev_x, prev_z = nx, nz
        prev_rim, prev_line = cur_rim, cur_line


def _render_trails(r3d):
    if not _trail:
        return
    pts = list(_trail)
    lx, lb, lt, lz, _ = pts[-1]
    if (lx - _hat_cx) ** 2 + (lb - _live_bot_y) ** 2 + (lz - _hat_cz) ** 2 > 1.0e-7:
        pts.append((_hat_cx, _live_bot_y, _live_top_y, _hat_cz, _time))
    if len(pts) < 2:
        return

    dur = max(0.05, _trail_duration)
    for i in range(len(pts) - 1):
        x0, b0, t0, z0, tm0 = pts[i]
        x1, b1, t1, z1, tm1 = pts[i + 1]
        l0 = max(0.0, 1.0 - (_time - tm0) / dur)
        l1 = max(0.0, 1.0 - (_time - tm1) / dur)
        f0, f1 = l0 * l0, l1 * l1
        p0, p1 = i / max(1, len(pts) - 1), (i + 1) / max(1, len(pts) - 1)

        r3d.quad(
            x0, b0, z0, x1, b1, z1, x1, t1, z1, x0, t0, z0,
            _sample_color(p0, _trail_alpha * f0),
            _sample_color(p1, _trail_alpha * f1),
            _sample_color(p1 + 0.12, _trail_alpha * f1 * 0.45),
            _sample_color(p0 + 0.12, _trail_alpha * f0 * 0.45),
            additive=True,
        )


def on_enable(ctx):
    _trail.clear()
    ctx.chat("ChinaHat & Trails включён")


def on_disable(ctx):
    global _has_state
    _trail.clear()
    _has_state = False


def on_update(ctx):
    global _time, _style, _accent, _secondary
    global _hat_enabled, _hat_radius, _hat_height, _hat_alpha
    global _trail_enabled, _trail_duration, _trail_alpha
    global _hat_base_y, _hat_tip_y, _hat_cx, _hat_cz
    global _live_bot_y, _live_top_y, _has_state

    if not ctx.in_world:
        _trail.clear()
        _has_state = False
        return

    _time = ctx.time
    _style = ctx.setting("Стиль", "Градиент")
    _accent = ctx.setting("Цвет", ctx.accent)
    _secondary = ctx.secondary
    _hat_enabled = bool(ctx.setting("Шляпа", True))
    _hat_radius = float(ctx.setting("Радиус", 0.56))
    _hat_height = float(ctx.setting("Высота", 0.27))
    _hat_alpha = float(ctx.setting("Прозрачность шляпы", 0.55))
    _trail_enabled = bool(ctx.setting("Шлейф", True))
    _trail_duration = float(ctx.setting("Длина", 0.75))
    _trail_alpha = float(ctx.setting("Прозрачность шлейфа", 0.58))

    p = ctx.player
    h = 1.52 if p.sneaking else 1.80
    _hat_cx, _hat_cz = p.x, p.z
    _hat_base_y = p.y + h + HAT_OFFSET_Y
    _hat_tip_y = _hat_base_y + _hat_height
    _live_bot_y = p.y + 0.06
    _live_top_y = p.y + (1.48 if p.sneaking else 1.76)

    if _trail_enabled:
        _update_trail(ctx)
    else:
        _trail.clear()
    _has_state = True


def on_render_3d(r3d, ctx):
    if not ctx.in_world or not _has_state:
        return
    if _hat_enabled:
        _render_chinahat(r3d)
    if _trail_enabled:
        _render_trails(r3d)
```
