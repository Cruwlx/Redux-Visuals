# Redux Scripts API

Redux поддерживает пользовательские скрипты на **Python 3** с 2D/3D рендером, текстом и нативными настройками прямо внутри ClickGUI (`Client → Scripts`).

## Быстрый старт

1. Открой ClickGUI (**Right Shift**) → **Client → Scripts**.
2. Введи имя файла и нажми **Новый** (или положи `.py` файл в папку `redux/scripts/`).
3. Вставь код прямо во встроенный редактор (кнопка **Вставить** или `Ctrl+V`) и нажми **Запустить** (`Ctrl+S`).
4. **ЛКМ** по карточке включает/выключает скрипт, **ПКМ** раскрывает настройки `SETTINGS`, кнопка **`</>`** открывает код.

> Требуется установленный Python 3 (`python3`, `python` или `py -3` в `PATH`).

## Метаданные скрипта

Заголовок задаётся комментариями или константами в начале файла:

```python
# @name My Script
# @desc Короткое описание, отображается прямо в карточке
# @author YourName
```

Поддерживаются также строковые константы `NAME`, `DESCRIPTION`, `AUTHOR`.

## Хелперы цветов

Все методы `r2d` и `r3d` принимают цвет в любом из форматов: `int` (`0xAARRGGBB`), hex-строку (`"#RRGGBB"`, `"#RRGGBBAA"`), кортеж `(r, g, b)` или `(r, g, b, a)`.

| Функция | Описание |
| --- | --- |
| `rgb(r, g, b)` | Непрозрачный цвет (`0..255`). |
| `rgba(r, g, b, a=255)` | Цвет с альфой (`0..255` или `float` `0.0..1.0`). |
| `argb(a, r, g, b)` | Порядок каналов ARGB. |
| `hex_color(value, alpha=None)` | Парсит `#RGB`, `#RGBA`, `#RRGGBB`, `#RRGGBBAA`, `0x...`. |
| `hsb(h, s, b, a=1.0)` | Цвет из HSV/HSB (`h`, `s`, `b`, `a` в диапазоне `0.0..1.0`). |
| `with_alpha(color, alpha)` | Заменяет альфа-канал у цвета. |
| `lerp_color(c1, c2, t)` | Плавная интерполяция между `c1` и `c2` (`t` от `0.0` до `1.0`). |

## Ограничения безопасности (FunTime)

Script API предназначен **только для косметических визуалов и HUD**:

- `ctx.entities` всегда пуст — нет доступа к чужим игрокам/мобам (невозможно сделать ESP, радар или HealthBar).
- Из `ctx.crosshair` убраны данные о сущности под прицелом.
- **Depth test в 3D-рендере всегда включён** и не может быть отключён (`see_through=True` вызывает `ValueError`).
- Запрещены опасные функции и импорты: `open`, `eval`, `exec`, `compile`, `input`, `breakpoint`, `os`, `sys`, `subprocess`, `socket`, `ctypes`, `pyautogui`, `pynput`, `win32api`, `SendInput`, `mouse_event`, `keybd_event`.

Разрешённые модули стандартной библиотеки: `math`, `random`, `colorsys`, `collections`, `itertools`, `functools`, `dataclasses`, `enum`, `typing`, `statistics`, `decimal`, `fractions`, `re`, `string`, `json`, `copy`, `heapq`, `bisect`, `array`, `abc`.
