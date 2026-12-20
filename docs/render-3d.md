# 3D рендер (`r3d`)

Передаётся первым аргументом в `on_render_3d(r3d, ctx)`.

!!! info "Depth test всегда включён"
    Все 3D-примитивы и 3D-текст в Redux рендерятся строго с включённым depth test (`CompareOp.GREATER_THAN_OR_EQUAL` / `Font.DisplayMode.NORMAL`). Отключить его из скрипта невозможно — геометрия и текст корректно перекрываются блоками и рельефом.

## Методы

| Метод | Описание |
| --- | --- |
| `r3d.line(x1, y1, z1, x2, y2, z2, color=..., width=1.5, additive=False)` | 3D линия. |
| `r3d.line_gradient(x1, y1, z1, x2, y2, z2, c1, c2, width=1.5, additive=False)` | 3D линия с градиентом. |
| `r3d.box(min_x, min_y, min_z, max_x, max_y, max_z, fill_color=..., outline_color=..., width=1.5, additive=False)` | Заполненный бокс + обводка. |
| `r3d.filled_box(min_x, min_y, min_z, max_x, max_y, max_z, color=..., additive=False)` | Только заливка бокса. |
| `r3d.box_outline(min_x, min_y, min_z, max_x, max_y, max_z, color=..., width=1.5, additive=False)` | Только контур бокса. |
| `r3d.block_box(bx, by, bz, fill_color=..., outline_color=..., width=1.5, expand=0.0, additive=False)` | Бокс вокруг блока по координатам. |
| `r3d.triangle(x1, y1, z1, x2, y2, z2, x3, y3, z3, c1, c2=None, c3=None, additive=False)` | Треугольник с вершинными цветами. |
| `r3d.quad(x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, c1, c2=None, c3=None, c4=None, additive=False)` | Четырёхугольник с вершинными цветами. |
| `r3d.circle(cx, cy, cz, radius, color=..., nx=0.0, ny=1.0, nz=0.0, segments=32, width=1.5, additive=False)` | Контур окружности в плоскости с нормалью `(nx, ny, nz)`. |
| `r3d.filled_circle(cx, cy, cz, radius, center_color, edge_color=None, nx=0.0, ny=1.0, nz=0.0, segments=32, additive=False)` | Заполненный круг. |
| `r3d.ring(cx, cy, cz, inner_r, outer_r, inner_color, outer_color=None, nx=0.0, ny=1.0, nz=0.0, segments=32, additive=False)` | Кольцо с градиентом от внутреннего к внешнему радиусу. |
| `r3d.sphere(cx, cy, cz, radius, color=..., rings=6, segments=24, width=1.0, additive=False)` | Каркас сферы. |
| `r3d.glow(x, y, z, size=0.5, color=..., roll=0.0, additive=True)` | Светящийся billboard-спрайт. |
| `r3d.text(text, x, y, z, color=..., scale=1.0, shadow=True, see_through=False, background=0)` | 3D-текст в мире. Параметр `see_through=True` запрещён. |
