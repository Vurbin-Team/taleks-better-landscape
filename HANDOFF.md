# HANDOFF: где остановились (обновлено 2026-12-31)

## Первое сообщение для нового чата
Прикрепить этот файл и последний `taleks-better-landscape-26.3.zip`, написать:
> Прочитай HANDOFF.md и продолжай. Отвечай по-русски, коротко. Решения по дизайну спрашивай кнопками. Ванильные деревья не трогай. В каждом ответе давай обновлённый HANDOFF.md.

## Порт: по одной версии, по очереди
| версия | loom | Fabric API | Lithostitched | статус |
|---|---|---|---|---|
| 1.21.11 (yarn 1.21.11+build.6) | 1.18-SNAPSHOT | 0.141.7+1.21.11 | 1.7.2-fabric-21.11 | готов, владелец: работает |
| 26.1 | 1.18-SNAPSHOT | 0.145.1+26.1 | 1.8.1-fabric-26.1 | готов, владелец: работает |
| 26.2 | 1.20-SNAPSHOT (Gradle 9.9.0) | 0.161.2+26.2 | 1.8.0-fabric-26.2 | готов, владелец: работает |
| 26.3 | 1.20-SNAPSHOT (Gradle 9.9.0, как в 26.2) | 0.170.0+26.3 | 2.0.8-fabric-26.3 | запускается (spark 31.12); владелец: небольшие подлаги при прогрузке чанков; вид мира не подтверждён |
| 26.4 | 1.18-SNAPSHOT | 0.169.4+26.4 | 2.0.9-fabric-26.4 | |

loader_version=0.20.1 везде.

## Что изменено для 26.3 (относительно 26.2)
- Данные переведены скриптом `docs/tools/port_26_3.py` (уже запущен): `configured_feature` -> `feature` без `config`, новые ключи density functions и шумов, `flat_cache`/`shared` -> `minecraft:cache`, убранные в Lithostitched 2.0 `mix`/`select`/`floor`/`offset`/`weighted_selector` -> ваниль.
- Surface rules: один модификатор `set_material_rule` (`surface.json`), сами правила в `worldgen/material_rule/`, порядок в `material_rule/surface.json`.
- `gen_*.py` всё ещё пишут формат 26.2: в 26.3 не запускать.
- Java: новые `Feature`, `PlacementFilter`, `MaterialCondition`; свой `AxisFunction` вместо `lithostitched:axis`; access widener удалён.
- `PeakCondition`: высоты берёт из `aquifers.surfaceLevel` overworld, привязка по `ServerLevelEvents.LOAD`.
- `surface_slope` (скалы на обрывах): ванильный градиент вместо heightmap, камень на краю уступа может появляться чаще. `slope` из Lithostitched тоже считает чуть иначе.
- Удалены `DensityHashMixin` и `SharedSurfaceHeightMixin` (их цели переписаны в игре).
- `shared` возвращён (без него при прогрузке чанков FPS падал до 20): свой hashCode, один sampler на компилятор, кэш по колонке; в JSON `minecraft:cache` -> `shared`. В игре НЕ проверен.

## Подвисания (spark THjvUVtFta, 31.12, после InjectorBiomeSourceMixin)
Доли активного времени Worker-Main: surface rules 36% (из них 63% обход дерева правил), плотность/заполнение 23%, сборка мешей клиента 17%, биомы 9% (было 46%: миксин работает), фичи 6%.
- Server thread 72% ждёт, MSPT медиана 9 мс, но есть пики до 389 мс (причина по этому профилю не видна).
- Render thread: много `glGetError` внутри `GlBuffer.map` (ожидание драйвера/GPU, ванильный код).
- RAM ПК занята на 14.8/15.9 ГБ.
- Сделано 31.12: общий гейт в `material_rule/surface.json` (stone_depth 3 + above_preliminary_surface) для 10 правил; `docs/tools/gate_surface.py` проверяет, что вид не меняется. В игре НЕ проверено, выигрыш не измерен. После повторного `port_26_3.py` запустить `gate_surface.py` снова.
- Миксин биомов удалить, когда Lithostitched выпустит фикс.
- Следующее: замер тем же маршрутом; для пиков `/spark profiler start --thread * --only-ticks-over 50`.

## Проверить в игре (26.3)
1. `gradlew build`, ошибки компиляции прислать целиком. Без Minecraft проверены только синтаксис и тесты математики.
2. `runClient`, новый мир. В `latest.log` искать `Mixin`, `Failed to parse`, `Unbound`, `peak condition failed`.
3. Сравнить с 26.2: горы (снег, градиент камня), скалы на обрывах, бухты, пруды, ручьи, арки, валуны, `/locate biome`.
4. Скорость генерации: spark, сравнить с 26.2.

## Что изменено для 26.2 (относительно 26.1)
- Gradle wrapper 9.9.0: этого требует Loom 1.20.
- `SharedDensityFunction`: `mapAll` → `mapChildren`, `HOLDER_HELPER_CODEC` → `DensityFunction.CODEC`.
- `PeakCondition.CODEC`: теперь `MapCodec` (условия поверхности).
- `DensityHashMixin`: `WeirdScaledSampler` заменён на `IntervalSelect`.
- Данные мода (JSON, NBT) не менялись: все ванильные ID и типы на месте.

## Про 26.1 (для справки)
- `#dirt` сузился → пруды используют `#substrate_overworld`; `random_patch` и `forest_rock` удалены из игры и заменены; сухая трава в windswept сохранена.

## Внимание
- `docs/tools/gen_*.py`: при запуске всех подряд 7 surface-JSON в `worldgen_modifier` расходятся с текущими (так уже в 1.21.1). Не перезапускать без сверки diff.

---
# Заметки по 1.21.1 (основная версия)

## locate biome + скорость (сделано 2026-12-26, в игре НЕ проверено, против Minecraft не компилировалось)
- `/locate biome taleks-better-landscape:<имя>`: stone_spires, tepui, forest_spires, cliffs, fjord, u_valley, valley_lake.
- Это биомы-метки только на Y>=256 (`docs/tools/gen_markers.py`): земля, растения, surface rules и фичи не меняются. Locate даёт X/Z, Y будет в небе.
- Бухты, пруды, ручьи, арки, мокрые луга: не зоны, а фичи/краска, через locate biome не ищутся (арки есть у stone_spires/tepui).
- Скорость, рельеф тот же: (1) surface rules: дешёвые условия раньше биома (`share.py`; после любого генератора запускать его); (2) `PeakCondition` slope: кольца высот только на крутых колонках; (3) инжекторы биомов: сначала климат (`ParameterMapMixin`).
- Метки стоят немного (7 лишних проверок на сэмпл выше земли), не замерено.
- Проверить: запуск, новый мир, каждый locate; spark до/после.

## Правило владельца (2026-12-26)
Такие генерации ВСЕГДА сглаживать: берега, дно и верх стенок, переходы не должны быть обрезанными и резкими. (Обрывы из `gen_cliffs.py` задуманы отвесными, их не меняли.)

## Статическая проверка 2026-12-26 (без компиляции Minecraft)
- `SharedDensityFunction` и `ArchFeature`: имена сверены с Yarn 1.21.1, ошибок не найдено. `ArchMathCheck` проходит.
- `placed_feature/arch.json`: `lithostitched:condition` + `sample_density` есть в ветке Lithostitched 21.1.
- Код мода не менялся. Ждём от владельца сборку и проверку (шаги ниже).

## Арки: редкие на равнинах и холмах (сделано 2026-12-26, владелец: «все работает»)
- Владелец не нашёл арки (зоны ~3% суши) и выбрал: зоны + редко на равнинах и холмах.
- `placed_feature/arch_rare.json` (шанс 1/150 на чанк, без расчёта шума) + `add_rare_arches.json`: plains, sunflower_plains, meadow, windswept_hills, windswept_gravelly_hills. Зонные арки не менялись. Частота: `chance`.
- `ArchMath`: sin/cos в таблице, форма та же (проверено хешем), постройка арки в Java-тесте в разы быстрее.
- ПРАВИЛО владельца: не ухудшать скорость генерации; сначала искать готовое, не дублировать.

## Баланс частоты форм (сделано 2026-12-26, в игре НЕ проверено)
- Владелец выбрал чаще: фэнтези, лесные шпили, обрывы, фьорды. Реже: ничего.
- Доля суши (маска >=0.5, расчёт `python docs/tools/shares.py`): фэнтези 2.25 -> 4.4%, шпили 0.43 -> 0.84%, обрывы 0.13 -> 0.27%, фьорды 0.86 -> 1.7%.
- Фэнтези: `fantasy_mask` -0.42 -> -0.32, камень в `steep_rock_gradient` 0.50 -> 0.40. Шпили: -0.55 -> -0.45, камень 0.62 -> 0.52.
- Обрывы: `ZONE_T` 0.68 -> 0.60. Фьорды (`gen_fjords.py`): эрозия 0.35 -> 0.27, вглубь суши continents 0.2 -> 0.3.
- Фэнтези включает вишнёвые рощи и зонные арки: их тоже стало больше.
- Проверять в новых чанках. Фьорды: на менее горных берегах стены могут быть ниже.

## Следующий шаг
1. Владелец 2026-12-26: «все работает» (после редких арок). Скорость отдельно не замерялась.
2. СЕЙЧАС ПРОВЕРЯЕТСЯ: компилятор density functions C2ME снова включён (из `fabric.mod.json` убран блок `custom`). Проверить запуск, создание нового мира, новые чанки.
   - Если вылет (раньше: AIOOBE в ASM `Frame.merge`), вернуть перед `"depends"`:
     `"custom": { "c2me:incompatibleConfig": ["vanillaWorldGenOptimizations.useDensityFunctionCompiler"] },`
3. Баланс сделан, проверить в игре. Дальше по выбору: сглаживание тепуи (ступени ~19 блоков), проверка обрывов/снега/шпилей. Порт на новые версии в самом конце.
- Урок U-долин: вести по готовому рельефу; сначала проверять сечение по ванильному сплайну `offset`.
- Обрывы, снег, шпили, тепуи не подтверждены отдельно.

## Скорость: исправление 2026-12-26 (в игре НЕ измерено)
- Причина: каждый слой `offset` брал предыдущий 2-4 раза, копии перемножались: `final_density` ~1 млн узлов (ваниль ~9 700), всё дерево обходилось на КАЖДОМ чанке. Долины и фьорды увеличили это ещё в 6 раз. Плюс маски биомов считались заново на каждый из 1536 сэмплов чанка, а `ParameterMap` хешировал всё дерево.
- Исправление: `SharedDensityFunction` (`taleks-better-landscape:shared`): обход один раз, значение один раз на колонку. Разметка в `docs/tools/share.py`, генераторы вызывают её сами; добавлены `cache_offset/factor/jaggedness.json` (priority 2000).
- Расчёт по JSON: обход 1 633 606 -> 4 840 узлов на чанк. JSON кроме меток не менялся (рельеф тот же). Узел проверен на заглушках классов Minecraft.
- ПРАВИЛО: новая функция в `worldgen/density_function` только 2D (кэш по колонке). Повтор `wrapped_marker` только через `share()`. Руками писал JSON: запустить `python docs/tools/share.py`.

## Арки (в игре НЕ проверены)
- Выбор владельца: в фэнтези-зонах, малые (проход ~10).
- `ArchFeature` + `ArchMath` (проверка `ArchMathCheck` проходит), `placed_feature/arch.json`: шанс 1/16 на чанк, зона через `lithostitched:sample_density` fantasy_mask>=0.5 (есть в Lithostitched 1.7.3), шаг local_modifications, все биомы overworld.
- Камень: stone, andesite, внизу mossy cobblestone. Ставится только на ровном сухом месте.
- Замечено: у force_placement побеждает меньший priority, значит cherry grove (1100) уступает горным биомам и долинной тайге. Не менялось.

## Фьорды (приняты владельцем 2026-12-26: «все супер»)
- Выбор владельца: только холодные берега, вода ~60, стены каменные крутые, верх скруглён.
- Река (`overworld/ridges`) у холодного горного берега опускается до Y48, море заливает. Priority 1090 (после долин). Temperature <= -0.15, erosion <= -0.35, continents -0.4..0.35.
- Расчёт сечения: вода ~58, стены над водой до ~60 (у самого моря ниже, 16-25), перегибы плавные. Без jaggedness, 3d noise, изгибов рек.
- Частота не посчитана. Заполнение водой (aquifer) не проверено.
- Камень на стенах: в `cliff_rock` (`gen_cliffs.py`) добавлены биомы grove, snowy_slopes, snowy_beach, river, frozen_river (действует на все крутые склоны в них, не только во фьордах).

## U-долины v2 (ОДОБРЕНЫ владельцем в игре 2026-12-26)
- v1 (своя линия шума) отклонена 2026-12-26: резала хребты, стенки-иглы и щели.
- v2 идёт по нулевой линии `overworld/ridges` (реки): там рельеф и так низкий. Дно Y66 шириной 60, река Y60 шириной ~20, пологие берега (BROOK_BANK 16), стенки по smoothstep, за 60 блоков выходят на нетронутую гору.
- Выбор владельца: всё дно зелёное. `biome_injector/valley_taiga.json`: тайга где valley_mask>=0.9 (до ~41 блока от оси), priority 800 (у force_placement побеждает МЕНЬШИЙ). Река внутри долины тоже biome taiga. `valley_floor_grass` удалён.
- Склоны ближе 90 блоков к реке стали ниже (~60% площади по |ridges|, дно ~21%). Вершины не тронуты. Если гор мало: уменьшить WALL_RUN до 40.
- Расчёт сечения: в горах ступени над водой <=1 блока, в предгорьях <=2. Без jaggedness, 3d noise и изгибов рек.

## Что проверено владельцем в игре
- Камень на склонах (первая версия), подстилка леса, пруды, болотистые луга.
- Оптимизации собираются и работают (mixin видны в профиле).
- Горы: высоты достаточно, НЕ менять.

## Не проверено (или явно не подтверждено)
- Обрывы 60-100 (редко) и снег на вершинах: `docs/tools/gen_cliffs.py`. Если обрывов не найти: уменьшить ZONE_T (0.68). Расчёт: 60+ блоков на ~1% суши или меньше.
- Камень на холмах только при крутизне 1:1 и круче по реальным блокам (`peak` mode `surface_slope`, FLAT_BELOW=1.0 в `gen_hill_slope_rock.py`). Если слишком зелено: вернуть камень на ступени шириной 2.
- Мох в лесах уменьшен в 2.5 раза.
- Горные ручьи (владелец пошёл дальше, не одобрял), песчаные полки, бухты (исправлен выход за 3x3, `CoveBoundsCheck`), зоны типов леса, озёра, реки с меандрами, noodle-пещеры.
- В `latest.log` искать `far chunk`.

## Скорость генерации (spark, доли CPU воркеров C2ME, не абсолютная скорость)
- Исходно: hash/equals density functions 30.5%, оценка высоты 15-32%, проверка камней 6.5%.
- Сделано: `DensityHashMixin` (кэш hashCode), `SharedSurfaceHeightMixin` (высоты общие на мир), `FlatGroundPlacement` (камни по heightmap).
- Последний замер (6MBjGbdMOV): hash/equals 13.7%, оценка высоты 8.9%, долгий тик 445 мс.
- Осталось: FNL noise (~17%, менять = менять мир), equals ~7%. Владельцу достаточно.
- `AI_AGENT_WORLDGEN_OPTIMIZATION_PROMPT.md` выполнен не весь.
- ПК владельца: RAM почти вся занята (14.8/15.9 ГБ), heap 4 ГБ.

## Рабочие заметки
- Minecraft-код здесь не компилируется (нет Fabric maven). Чистая Java проверяется: `java -m jdk.compiler/com.sun.tools.javac.Main -d /tmp/o src/main/java/taleksbetterlandscape/{CoveMath,CoveShape,PeakMath,HeightCache,ShelfMath,PondMath,BrookPlan}.java src/test/java/taleksbetterlandscape/*.java`, затем запустить каждый `*Check`.
- Профиль `.sparkprofile`: protobuf, схемы `lucko/spark/spark-common/src/main/proto`; в dev-запуске имена классов уже Yarn.
- Исходники Lithostitched для 1.21.1: ветка `21.1`. Surface rules: меньший priority применяется первым и побеждает.
- Шум для расчётов: pip `pyfastnoiselite` (тот же FastNoiseLite, seed другой).
- Claude Doc с гайдлайном из чата не открывается.

---
Ниже старые технические заметки. Где расходятся с разделом выше, верен раздел выше.

# .agent-notes.md — Talek's Better Landscape (hand-off for a new chat)

Working copy: `taleks-better-landscape-1.21.1` (Yarn 1.21.1+build.3, Fabric API 0.116.12+1.21.1, Lithostitched 1.7.3-fabric-21.1,
loader 0.20.1, loom 1.19-SNAPSHOT, plugin `net.fabricmc.fabric-loom-remap`, Java 21 target). Owner runs it on Windows, Java 26, via runClient.
Reply to the owner in Russian, short and direct, no filler.

## Goal and constraints (user's wording)
- "хочу разработать план по улучшению генерации мода, что бы она была более вариативной и смесь фентези и реальной жизни,
  красивые фентезийные ландшафты, горные массивы, обрывистые горы, красивые большие луга и холмы". Method: simple biomes first, then complex;
  Claude asks questions with answer options, the owner picks; a guideline with a card per biome. "Я хочу сделать это качественно."
- "давай сделаем первый этап НО начнем с версии 1.21.1 и когда закончим со всем начнем портировать на новые версии".
- "у меня есть мод на кастомные деревья которые заменяют обычные деревья, поэтому ты ничего с обычными деревьями не делай".
- Hills: "расширить холмы но не в высоту а в длину побольше на блоков 30-50" (done).
- Slopes: "на крутых участках холмов есть генерация градиентного камня, используй ее".
- Forest floor: moss (carpet and blocks), ferns and tall grass, flowers and mushrooms; medium density.
- Guideline doc (Claude Doc, v0.5, in Russian): https://claude.ai/artifact/VFQe8va6vXvznQ85fSfvV4 . Decisions are also in long-term memory (area taleks-better-landscape).

## Found
- Lithostitched 1.7.x bug: `ParameterMap.mapAll` puts into the map it iterates (CME on every `force_placement` with a density-function parameter).
  Fixed by `mixin/ParameterMapMixin` (copy of 1.8.0 logic). In 1.7.x `lithostitched:offset` needs x_offset and z_offset.
- 1.21.1 has no `NoiseRouter.preliminarySurfaceLevel()` (1.21.9+); height comes from `ChunkNoiseSampler.estimateSurfaceHeight` (access widener).
- 1.21.1 lacks `short_dry_grass`/`tall_dry_grass` (-> dead_bush, short_grass), `block_blob` (-> `forest_rock`), `trapezoid` int provider (-> weighted_list).
- Lithostitched 1.5.2 (the only one for 1.21.9-1.21.10) has no fast_noise / force_placement / mix / cellular: 1.21.9-10 build skipped by the owner.
- Speed: removing `open_relief.json` + `valley_floor.json` made generation ~1.5x faster (stage 1 was ~1/3 of time). `PeakCondition` did ~800
  column estimates per chunk; fixed (8 directions, CELL 8, shared `HeightCache`). Spark profile of the Server thread only: server blocks in
  `getChunkBlocking` waiting for workers; `InjectorBiomeSource.getBiome`: 68% climate sampler, 28% hashing in `ParameterMap.matches`.
  The remaining ~2/3 of slowness is NOT explained: no worker-thread profile yet.
- "Cut" look of hills came from my hard 3-block terrace steps (now soft) and probably vanilla `canyon` carvers (removed in lowland biomes, unconfirmed).
- `minecraft:steep` only fires on ~2 blocks rise per block, useless for hills: hence the new `slope` mode in `peak`.
- Existing `hill_terraces.json` is the gradient stone rule (peak `fraction` mode, min_relief 32/40, excludes relief >= 56); new hills have relief ~25-35.

- Stone painting edges were 4x4 squares: HeightCache values are per 4x4 column and `own`/slope were taken from them directly. Fixed: `HeightCache.smooth` (bilinear), used for `own` and slope in `PeakCondition` (all modes, so mountains' fraction bands are smooth too). Compiled/tested standalone only.
- Relief (peak/foot/tooLow, per 8x8 cell) made 8x8 squares too (relief-gate edges 100% on 8-grid lines in simulation): `PeakCondition.relief()` now blends the 4 nearest cell centres (11% = random after). Gate coverage on gentle hills drops ~15% relative at min_relief 22 (averaging removes outlier cells), tune `min_relief` if hills lose stone. Simulations: `docs/tools/Sim.java` (+ Sim2/Sim3 logic in chat only). PeakCondition itself is still NOT compiled against Minecraft.
- Surface holes/trenches in plains (user screenshots 2026-12-18): suspected cave/canyon carvers (carver biome = biome of the SOURCE chunk, radius 8 chunks, so biome-key removal leaks). `caves/entrances` is already +20 (no_cave_entrances). Second suspect: noodle caves (`final_density = min(..., overworld/caves/noodle)`, no depth limit, y -60..320): `no_surface_noodles.json` adds a gradient to noodle so there are none above y~58 (0 at y50, 64 at y58). Not confirmed in game; test in a NEW world (old chunks keep their holes); if holes remain, next suspects: noise caves near surface, lower `cave` carver y max via datapack override of minecraft:cave.

## Ruled out
- 1.21.9-10 with Lithostitched 1.5.2. `minecraft:steep` for hill slopes. Stage 1 as the only cause of slow generation.

## Changed (this project)
- Build/metadata for 1.21.1; access widener (Yarn names: `noiseConfig`, `chunkNoiseSampler`, `estimateSurfaceHeight`, MaterialRules classes).
- Java: `HeightCache` (new), `PeakMath` (8 directions, `SLOPE` mode, `slope()`, `inRange()`), `PeakCondition` (HeightCache, CELL 8, slope branch — NOT compiled
  against Minecraft here), `mixin/ParameterMapMixin`, `TalekSBetterLandscape` (`no_beach_carvers`, `no_canyons` (canyon carver removed in ALL overworld biomes), `no_meadow_cave_carvers` (cave carver removed in plains/sunflower_plains/meadow)), `src/test/.../PeakMathCheck` (passes).
  Run check: `java -m jdk.compiler/com.sun.tools.javac.Main -d /tmp/pm src/main/java/taleksbetterlandscape/{PeakMath,HeightCache}.java src/test/java/taleksbetterlandscape/PeakMathCheck.java && java -cp /tmp/pm taleksbetterlandscape.PeakMathCheck`
- Data: `docs/tools/gen_open_relief.py` generates stage 1 (`open_relief`, `valley_floor`, `open_land_mask`, `hill_*`, `fast_noise_config/meadow_waves,hill_*`).
  Old `forest_hills` modifier, `forest_hills.json`, `hills` config removed; `forest_hills_mask.json` KEPT (used by `forest_spire_mask`).
  Windswept dry grass block swap, NBT DataVersion 3955, `docs/TUNING_RU.md` updated.
- Vanilla data for checking names: `git clone --depth 1 --branch 1.21.1-data https://github.com/misode/mcmeta.git`; Yarn: github FabricMC/yarn branch 1.21.1.

## Next
1. DONE, untested in game: `hill_slope_rock.json` (generator `docs/tools/gen_hill_slope_rock.py`; peak slope: solid >= 0.47, then a 5-step dither ramp 0.42..0.27 (calibrated by simulation to the coverage of the first approved version: solid 0.5 / half from 0.28 on the OLD blocky slope, which took only 0.125-steps and read ~0.05 higher) with its own noise `hill_slope_dither`, 15..85% stone; min_relief 22, priority 925). Tune RAMP in the script. Edges were hard 4-8 block rectangles because slope comes from a 4x4 height grid.
2. DONE, untested in game: forest floor features `forest_floor_features.json` (+ `forest_moss_patch`, 6 `forest_floor_*` placed features, step vegetal_decoration, WORLD_SURFACE_WG so it grows under canopy). Tune density in `placed_feature/forest_floor_*.json`. Check in game: moss patches not floating, ferns under canopy, no feature order cycle error.
3. Forest type zones: DONE, untested in game (owner chose: conifer via `taiga` biome injector `foothills_taiga.json` in mountain_mask 0.12..0.3799; mossy via surface rule `wet_forest_moss.json` (generator `docs/tools/gen_wet_forest_moss.py`, noise `forest_wet`, moss_block patches Y 62..68 ~35% / 69..76 ~12%); light groves unchanged). Unknown: real width of the foothill belt (mountain_mask distribution not sampled), extra biome injector costs a bit of biome lookup time. Still open in stage 2: forest relief (hollows, small ravines).
4a. Stage 3 lakes: DONE, untested in game (owner chose ~7% of open land): `lake_bowls.json` (priority 1060, after open_relief 1050), `lake_zone` density + noise, generated by `docs/tools/gen_open_relief.py` (P: LAKE_*). Simulated: +6-7% water, 6.5 deep, banks 0.15. Real share unknown, tune LAKE_T50. Rivers: DONE, untested in game: meanders via `lithostitched:shift` of the ridges noise node inside the EXISTING `ridges.json` (mod already replaces overworld/ridges with its own simplex `fast_noise_config/ridges`, freq 0.001; rivers there are ~40 blocks wide so no widening), generator `docs/tools/gen_rivers.py` (MEANDER=80, FREQ=0.004, simulated length x1.2-1.3; backup `docs/tools/ridges.original.json`). Never make the shift depend on mountain_mask/open_land_mask (cycle via ridges_folded). Check in game: river biome width, no vanishing rivers, banks smooth. Still to do in stage 3: mountain brooks with cascades, ponds/marshy meadows.
4. Then guideline section 7 stages 3-8: water (rest of stage 3), mountains (peaks, towers, snow only on summits, up to Y=240),
   plateaus / table mountains / 60-100 block cliffs / U-valleys, fjords (rare, 40-60 block walls), fantasy (spires, cherry grove, tepui, arches), balance.
5. Speed: get a worker profile (`/spark profiler start --thread * --interval 10 --timeout 30`, send the original .sparkprofile zipped);
   consider replacing `mountain_mask` density parameters in 8 of 9 biome injectors by vanilla parameter ranges.
6. At the very end: port everything to 1.21.11 (and others): redo HeightCache/slope mode with `preliminarySurfaceLevel`, keep ParameterMapMixin.
Open guideline questions: lake rarity; how new meadows/hills meet `cherry_grove`, windswept and forest spires.

## Session 2026-12-24/25
- DONE and approved by the owner in game: ponds (`PondFeature`, `PondMath`, placed_feature/pond chance 100, step lakes; graded banks, moss, sugar cane, lily pads)
  and wet meadow patches (`docs/tools/gen_wet_meadow.py`, MOSS 0.50 / MUD 0.66). Forest moss halved (wet_forest_moss BANDS 0.28/0.47, forest_floor_moss count 0..1).
  The owner saw the first version in game; "all good" refers to the final one.
- Pond check: `PondMathCheck` (passes, width 7..19).
- Stage 3 remaining: mountain brooks with cascades.
- DONE, untested in game, not compiled against Minecraft: mountain brooks (`BrookFeature`, `BrookPlan`, `gen_brooks.py`, step lakes, chance 40; owner chose: 2-4 wide, steps plus rare falls, rare).
  Check `BrookPlanCheck` passes. Next after brooks are approved: guideline stage 4, mountains.
- 2026-12-25 crash at world start with C2ME (opts-dfc 0.4.0-alpha.0.30): AIOOBE in ASM Frame.merge while compiling density functions (during Lithostitched biome injectors).
  Workaround: `custom.c2me:incompatibleConfig` in fabric.mod.json disables only C2ME's density function compiler. Not confirmed in game. Offending function not identified
  (the trace passes through lithostitched:mix, the failure itself is in a cache node). Keeping DFC would need bisection in game.
- 2026-12-25 optimisation pass 1 (docs/WORLDGEN_OPTIMIZATION_REPORT_RU.md): HeightCache per-world tables, ShoreShelf early exit, small allocations. Not compiled against Minecraft, no profile. OptimizationCheck passes. Next: spark worker profile.
