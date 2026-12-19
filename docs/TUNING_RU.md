# Рельеф: как устроено и что крутить

Всё построено на Lithostitched 1.7.3 (1.21.1). Менять можно только JSON-файлы. Новые чанки генерируются
с новыми настройками, старые остаются как есть.

## Идея
Рельеф и биомы привязаны к одним и тем же «маскам», поэтому горы всегда горные биомы, а скалы только там, где горы.

| Слой | Инструмент Lithostitched | Файлы |
|---|---|---|
| Хребты: острые гребни + складчатые гряды + зубцы | `fast_noise` (ridged), `shift` (искривление), `axis`+`sin` (параллельные гряды), `wrap_density_function` на `overworld/offset` | `mountain_ridges`, `density_function/mountain_*`, `fast_noise_config/mountains, mountain_warp_*, mountain_fold_phase, crags` |
| Windswept (разбитые холмы) | то же, маска по эрозии ~0.5 | `windswept_mask`, `windswept_ridges` |
| Луга (мягкие волны) и холмы (купола, гряды, террасы), дно долин у уровня моря | `fast_noise` (simplex), `mix`, `floor`, `axis`+`sin`, `wrap_density_function` на `overworld/offset` дважды (приоритеты 900 и 1050). Генерируется скриптом `docs/tools/gen_open_relief.py` | `open_relief`, `valley_floor`, `density_function/open_*, hill_*`, `fast_noise_config/meadow_waves, hill_*` |
| Фэнтези: карстовые башни | `cellular` (distance + cell_value, одинаковый salt), `select` (3 высоты), `shift` | `spire_*`, `fast_noise_config/spire_*` |
| Редкие низкие башни в лесах | та же схема `cellular` + `select`, отдельная редкая зона (ванильный шум `forest_spire_zone`) | `forest_spires`, `density_function/forest_spire_*`, `fast_noise_config/forest_spire_*` |
| Фэнтези: столовые горы | `floor` (ступени) | `tepui_delta`, `fast_noise_config/tepui` |
| Плавный переход фэнтези и обычного рельефа | `mix` | `fantasy_terrain`, `fantasy_delta` |
| Биомы под рельеф | `biome_injector` / `force_placement` с density function в параметрах | `biome_injector/*` |
| Скалы только в горах | `add_surface_rule` | `steep_rock_gradient` |
| Валуны в зонах гор | `add_features` + `lithostitched:condition` / `sample_density` | `add_mountain_boulders`, `placed_feature/mountain_boulder` |

## Основные ручки
| Что изменить | Где | Сейчас |
|---|---|---|
| Высота гор | `density_function/mountain_relief.json`, первый множитель | `0.8` (1.0 ≈ 128 блоков) |
| Сколько гор | `density_function/mountain_mask.json`, `ramp` по эрозии (0.15 .. 0.6) | горы ~8% суши |
| Резкость гребней | `mountain_shape.json`, `square` над `r01` (убрать = мягче) | `square` |
| Луга, холмы, дно долин | `docs/tools/gen_open_relief.py`, словарь `P` (значения в блоках), затем запустить скрипт | волны лугов ±8, холмы 25, дно долин y=66 |
| Как часто фэнтези | `fantasy_mask.json`, `ramp(..., 0.42, 0.58)` и порог `0.50` в `steep_rock_gradient.json` | ~3% суши |
| Редкость лесных башен | `forest_spire_mask.json`, `ramp(..., 0.55, 0.70)` (выше числа = реже) и порог `0.62` в `steep_rock_gradient.json` | ~1.3% суши |
| Высота лесных башен | `forest_spire_delta.json` в `select`: `0.11` и `0.20` (14 и 26 блоков) | до 26 блоков |
| Количество башен в зоне | `forest_spire_delta.json`, диапазон `[0.1, 0.5]` / `[0.5, 1]` и радиус `0.26` | ~6–10 на зону |
| Какие биомы горные | `biome_injector/*.json` и список `MOUNTAIN_BIOMES` в `steep_rock_gradient.json` | 8 ванильных |

## Отключить слой
Заменить содержимое файла в `worldgen_modifier/` на `{ "type": "lithostitched:no_op" }`
(для биомных инжекторов: удалить файл).
- Без фэнтези целиком: `fantasy_terrain.json`, `biome_injector/fantasy_cherry_grove.json`
- Без новых лугов и холмов: удалить `open_relief.json` и `valley_floor.json` (рельеф станет ванильным)
- Без лесных башен: `forest_spires.json`

## Замечания
- Превью в `docs/previews` посчитаны по высоте `offset` (без ванильного 3D-шума и jaggedness), в игре горы будут чуть выше и рваннее.
- Моды с биомами/структурами, привязанными к тегам вроде `is_mountain`, увидят эти биомы там, где теперь горы.

## Скалистые пики (`rocky_peaks.json`)
Работает только в `jagged_peaks`, `stony_peaks`, `frozen_peaks`. Все ручки это числа в JSON.

| Что изменить | Где | Сейчас |
|---|---|---|
| Сколько склонов становится камнем | `lithostitched:slope` `[2, 256]` в `rocky_peaks.json` (больше число = только круче) | от 2 блоков перепада |
| Доля камня на пологих склонах | порог `peak_rock_cover` у `slope [1,1]` (выше = меньше камня) | -0.05 |
| Камень на ровном | убран намеренно, ветки `slope [0,0]` нет | нет |
| Где кончаются предгорья | `peak` `fraction min` и `min_relief` | 0.10 / 48 |
| Размер шапки без изменений | `peak` `drop min` | 15.001 |
| Размер пятен породы | `firstOctave` в `worldgen/noise/peak_rock_tone.json` и `peak_rock_cover.json` | -3 / -4 |
| Трава в горах | в `mountain_blocks.json` список биомов у ветки `grass_block` | meadow, windswept (без `stony_peaks`) |

## Форма пиков (`peak_mask`, `peak_crags`)
Работает только там, где `mountain_mask > 0.62`. Если поменяешь порог 0.62 у `peaks_*.json` в `biome_injector`, поменяй и в `peak_mask.json` (число `-0.62`).

| Что изменить | Где | Сейчас |
|---|---|---|
| Насколько выше хребты ядра | множитель `0.18` у `peak_massif` в `peak_crags.json` (0 = не поднимать) | 0.18 (до 23 блоков) |
| Сколько мелких пиков убрать | множитель `-0.48` (это 0.6 от 0.8) у `peak_crag_term`; 0 = оставить как в базе, -0.8 = убрать совсем | -0.48 |
| Насколько плавно предгорья переходят в горы | `2.63` в `peak_mask.json` (меньше = ещё плавнее, но тогда и порог 0.62 надо отодвинуть) и квадрат `square` | 0.62 -> 1.0, квадратично |
| Выключить изменение формы целиком | удалить `lithostitched/worldgen_modifier/peak_relief.json` | |

## Террасы холмов (`hill_terraces.json`)
| Что изменить | Где | Сейчас |
|---|---|---|
| Список биомов | `biome_is` | травяные биомы (см. спек, раздел 12) |
| Какие холмы считаются холмами | `min_relief` у `peak`: 40 сплошь, 32 россыпью; верхняя граница 56 в условии `not` (выше это уже горы, не красится) | 40 / 32 / 56 |
| Где кончается трава у подножия | `fraction min` | 0.12 |
| Границы мох / туф / андезит / камень | 0.30 / 0.55 / 0.80 | |
| Камень на ровных площадках | убран намеренно | нет |
| Выключить террасы целиком | удалить `hill_terraces.json` | |

## Камень на крутых склонах холмов (`hill_slope_rock.json`)
Генерируется `python docs/tools/gen_hill_slope_rock.py` из `hill_terraces.json`, правь константы в скрипте и запускай заново.
| Что изменить | Где | Сейчас |
|---|---|---|
| Крутизна сплошного камня | `SLOPE_SOLID` (блоков высоты на блок; сглаженная крутизна, она примерно на 0.05 ниже старой ступенчатой) | 0.47 |
| Мягкий край (ступени крутизна, порог шума: 15%..85% камня) | `RAMP` | 0.42..0.27 |
| Какие холмы красятся | `MIN_RELIEF` (верхняя граница 56 берётся из `hill_terraces`) | 22 |
| Приоритет | `priority` в скрипте (ниже `hill_terraces` по номеру = раньше) | 925 |
| Выключить | удалить `hill_slope_rock.json` | |

## Подстилка леса (`forest_floor_features.json`)
Мох (`forest_moss_patch`, пятна радиус 2-4: ковёр мха, трава, папоротник), крупный папоротник, высокая трава, цветы, грибы.
Высота берётся по `WORLD_SURFACE_WG`, поэтому растёт и под кронами. Плотность: `count` / `chance` в `placed_feature/forest_floor_*.json`
(мох 0-2 на чанк, папоротник 1/3, трава 1/4, цветы 1/4, грибы по 1/12). Биомы: forest, birch_forest, old_growth_birch_forest, taiga, old_growth_pine_taiga, old_growth_spruce_taiga.
Выключить: удалить `forest_floor_features.json`.

## Шумовые пещеры у поверхности (`no_surface_noodles.json`)
Лапша-пещеры (noodle) в ванили не ограничены глубиной и вылезают узкими щелями на склонах. Здесь они отключены выше Y=58 (градиент 50..58 в `y_clamped_gradient`). Чтобы вернуть их выше, подними `from_y`/`to_y`; выключить: удалить файл.

## Типы леса (этап 2, часть «зоны типов леса»)
Выбрано: хвойный через биом, мшистый землёй, лиственный как был (деревья не трогаем, их ставит отдельный мод по ванильным биомам).
| Тип | Как делается | Где крутить |
|---|---|---|
| Светлые лиственные рощи | ванильные forest / birch_forest, без изменений | |
| Альпийский хвойный (только ель) | инжектор биома `taiga` в поясе предгорий | `biome_injector/foothills_taiga.json`: `mountain_mask` 0.12..0.3799 (ниже 0.38, где начинаются `slopes_*`; шире пояс = меньше нижняя граница), `temperature` -0.45..0.3, `humidity` от -0.1 |
| Влажный мшистый | пятна `moss_block` на земле у воды (Y 62..68, ~35%) и во влажных низинах (Y 69..76, ~12%), мягкий край дизерингом | `docs/tools/gen_wet_forest_moss.py`: `BANDS` (верх полосы по Y, порог шума: меньше = больше мха), `BIOMES`; шум `noise/forest_wet.json` |
Выключить: удалить `foothills_taiga.json` и/или `wet_forest_moss.json`.
