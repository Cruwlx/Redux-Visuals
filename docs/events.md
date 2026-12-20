# События и контекст

## Хуки жизненного цикла и рендера

Определи нужные функции на верхнем уровне скрипта:

| Функция | Когда вызывается |
| --- | --- |
| `on_enable(ctx)` | При включении или запуске скрипта. |
| `on_disable(ctx)` | При выключении или выгрузке скрипта. |
| `on_tick(ctx)` | Каждый игровой тик (20 раз в секунду). |
| `on_update(ctx)` | Каждый кадр рендера с актуальными `ctx.dt` и интерполированной позицией игрока (в мире синхронизируется с `on_render_3d`). |
| `on_render_2d(r2d, ctx)` | Каждый кадр для 2D HUD и текста. |
| `on_render_3d(r3d, ctx)` | Каждый кадр для 3D геометрии и 3D текста в мире. |
| `on_attack(target, hit_pos, ctx)` | При ударе по сущности (`target` содержит `type` и `is_player`; `hit_pos` — `x`, `y`, `z`). |

## Объект `ctx` (`ScriptContext`)

### Поля

| Поле | Тип | Описание |
| --- | --- | --- |
| `ctx.time` | `float` | Время работы клиента в секундах. |
| `ctx.dt` | `float` | Время с прошлого кадра в секундах. |
| `ctx.partial_ticks` | `float` | Текущий `partialTicks` кадра (`0.0..1.0`). |
| `ctx.fps` | `int` | Текущий FPS. |
| `ctx.screen_w`, `ctx.screen_h` | `float` | Логический размер экрана для `r2d`. |
| `ctx.in_world` | `bool` | `True`, если игрок находится в мире. |
| `ctx.gui_open` | `bool` | `True`, если открыт какой-либо экран GUI. |
| `ctx.server` | `str` | IP сервера, `Singleplayer`, `Multiplayer` или `Menu`. |
| `ctx.accent` | `int` | Основной акцентный цвет темы (ARGB). |
| `ctx.secondary` | `int` | Второй цвет темы (ARGB). |
| `ctx.player` | `obj` | Интерполированные данные локального игрока (см. ниже). |
| `ctx.camera` | `obj` | Позиция, углы и матрицы камеры. |
| `ctx.crosshair` | `obj` | `hit_type` (`"block"` или `"none"`) и координаты блока `x`, `y`, `z`. |
| `ctx.settings` | `dict` | Текущие значения настроек из `SETTINGS`. |

### Поля `ctx.player`

`name`, `x`, `y`, `z` (интерполированы по `partial_ticks`), `tick_x`, `tick_y`, `tick_z` (сырые тиковые координаты), `vx`, `vy`, `vz`, `yaw`, `pitch`, `health`, `max_health`, `hunger`, `on_ground`, `sprinting`, `sneaking`, `hurt_time`, `item`.

### Методы `ctx`

| Метод | Описание |
| --- | --- |
| `ctx.setting(name, default=None)` | Возвращает значение настройки по имени. |
| `ctx.chat(message)` | Выводит сообщение в чат с префиксом `[Py]`. |
| `ctx.notify(message)` | Выводит уведомление в чат. |
| `ctx.log(message)` | Выводит строку в чат (туда же попадает `print(...)`). |
| `ctx.sound(pitch=1.0)` | Проигрывает короткий UI-звук. |
| `ctx.world_to_screen(x, y, z)` | Проецирует мировые координаты в экранные `(sx, sy)` или `None`. |
