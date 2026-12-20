# 2D рендер (`r2d`)

Передаётся первым аргументом в `on_render_2d(r2d, ctx)`.
Доступны поля `r2d.width` и `r2d.height` (равны `ctx.screen_w` и `ctx.screen_h`).

## Фигуры

| Метод | Описание |
| --- | --- |
| `r2d.rect(x, y, w, h, color=0xFFFFFFFF)` | Прямоугольник. |
| `r2d.rounded_rect(x, y, w, h, radius=4.0, color=0xFFFFFFFF)` | Скруглённый прямоугольник. |
| `r2d.rounded_rect_corners(x, y, w, h, tl, tr, br, bl, color=0xFFFFFFFF)` | Скругление с отдельными радиусами углов. |
| `r2d.gradient_rect(x, y, w, h, radius=0.0, c1=..., c2=..., horizontal=False)` | Вертикальный или горизонтальный градиент. |
| `r2d.gradient_rect_4(x, y, w, h, radius, tl, tr, br, bl)` | 4-угловой градиент. |
| `r2d.outline(x, y, w, h, thickness=1.0, color=0xFFFFFFFF)` | Обводка прямоугольника. |
| `r2d.rounded_outline(x, y, w, h, radius=4.0, thickness=1.0, color=0xFFFFFFFF)` | Скруглённая обводка. |
| `r2d.circle(cx, cy, radius, color=0xFFFFFFFF)` | Круг. |
| `r2d.circle_outline(cx, cy, radius, thickness=1.0, color=0xFFFFFFFF)` | Кольцо/контур круга. |
| `r2d.arc(cx, cy, radius, thickness=2.0, progress=1.0, color=0xFFFFFFFF)` | Дуга (`progress` от `0.0` до `1.0`). |
| `r2d.line(x1, y1, x2, y2, thickness=1.0, color=0xFFFFFFFF)` | Линия между двумя точками. |

## Эффекты и прочее

| Метод | Описание |
| --- | --- |
| `r2d.blur(x, y, w, h, radius=6.0, strength=4, tint=rgba(14,16,24,120))` | Kawase блюр области. |
| `r2d.glass(x, y, w, h, radius=6.0, alpha=1.0)` | Эффект Liquid Glass. |
| `r2d.shadow(x, y, w, h, radius=6.0, blur=10.0, color=..., spread=0.0, ox=0.0, oy=0.0)` | Тень. |
| `r2d.head(x, y, size, radius=4.0)` | Голова локального игрока. |
| `r2d.push_scissor(x, y, w, h)` / `r2d.pop_scissor()` | Область отсечения (scissor). |

## Текст и проекция

| Метод | Описание |
| --- | --- |
| `r2d.text(text, x, y, size=9.0, color=..., font='medium', align='left', valign='top', alpha=1.0)` | Отрисовка MSDF-текста. |
| `r2d.text_centered(text, cx, cy, size=9.0, color=..., font='medium')` | Центрированный текст. |
| `r2d.text_gradient(text, x, y, size=9.0, c1=..., c2=..., horizontal=True, font='medium', align='left', valign='top')` | Градиентный текст. |
| `r2d.text_3d(text, x, y, z, size=8.0, color=..., font='medium', bg_color=None, pad=3.0, radius=3.0)` | Проекция текста из 3D в 2D. |
| `r2d.text_width(text, size=9.0)` | Приближённая ширина строки. |
| `r2d.text_height(size=9.0)` | Приближённая высота строки. |
| `r2d.world_to_screen(x, y, z)` | Возвращает `(sx, sy)` или `None`. |

Доступные шрифты: `'medium'`, `'manrope'`.
Выравнивание: `align` = `'left' | 'center' | 'right'`, `valign` = `'top' | 'middle' | 'bottom' | 'baseline'`.

## Пример HUD-панели

```python
# @name Mini HUD
# @desc FPS и координаты игрока

def on_render_2d(r2d, ctx):
    if not ctx.in_world:
        return
    p = ctx.player
    r2d.blur(12, 12, 150, 40, radius=8, strength=4, tint=rgba(12, 14, 22, 130))
    r2d.text_gradient("Redux", 20, 18, size=9.0, c1=ctx.accent, c2=ctx.secondary)
    r2d.text(f"FPS: {ctx.fps} | {p.x:.1f} {p.y:.1f} {p.z:.1f}", 20, 32, size=6.8, color=0xFFE6EAF2)
```
