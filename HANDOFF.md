# HANDOFF: где остановились (обновлено 2026-12-25)

## Первое сообщение для нового чата
Прикрепить этот файл и последний `taleks-better-landscape-1.21.1.zip`, написать:
> Прочитай HANDOFF.md и продолжай. Отвечай по-русски, коротко. Решения по дизайну спрашивай кнопками. Ванильные деревья не трогай.
> В каждом ответе давай обновлённый HANDOFF.md.

## Сейчас ждём от владельца
1. Собрать последний архив и запустить мир с C2ME. В логе должно быть `Disabling config vanillaWorldGenOptimizations.useDensityFunctionCompiler`.
2. Снять профиль: `/spark profiler start --thread * --interval 10 --timeout 60`, лететь в новые чанки, прислать `.sparkprofile` в zip.
3. Проверить в новых чанках: горные ручьи, песчаные полки у океана, камень на склонах, скалистые бухты (нет ли ступеньки с одной стороны).
4. Найти в `latest.log` строку `far chunk` (запись фичи за пределы разрешённой области). Если есть, прислать.

## Состояние
- Проверено владельцем в игре: камень на склонах (до оптимизации), подстилка леса, пруды и болотистые луга.
- Не проверено в игре: зоны типов леса, большие озёра, реки с меандрами, noodle-пещеры, горные ручьи (собирались, мир упал из-за C2ME).
- Не компилировалось: оптимизация (проход 1, `docs/WORLDGEN_OPTIMIZATION_REPORT_RU.md`).
- Исправлено 25.12, не компилировалось с Minecraft: скалистые бухты писали за область 3x3 чанка. `CoveBoundsCheck` проходит.
- Дальше по плану: после проверки ручьёв этап 4 гайдлайна (горы). Порт на новые версии в самом конце.

---
Ниже полные технические заметки (`.agent-notes.md`). Где они расходятся с разделом выше, верен раздел выше.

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
- 2026-12-25 cove bounds fix: `CoveMath.WRITE_MIN`=16; plan() skips window columns below it and fades the lift towards it. Before: 44% of synthetic coves
  planned TERRAIN blend columns up to 5 blocks outside the 3x3 write area (never sand). Check: `CoveBoundsCheck`. Pond and brook bounds reviewed by reading: inside.
- Статус AI_AGENT_WORLDGEN_OPTIMIZATION_PROMPT.md: выполнен НЕ весь. Нет: замеров, сборки и тестов в игре, Pond/Brook, глубокой проверки RockyCove, анализа density functions и surface rules,
  проверки Lithostitched 1.8.0 / mixin, причины C2ME DFC. Дальше: по профилю владельца.

## Профиль 25.12 (ZsxSeh4sYI.sparkprofile, 60 с, 5 c2me-worker заняты ~100%, DFC выключен). Доли CPU воркеров, пересекаются
- hashCode/equals density functions 30.5% (ChunkNoiseSampler.getActualDensityFunction -> HashMap). Кандидат №1: кэшировать hashCode (mixin).
- estimateSurfaceHeight в аквиферах 14% (ваниль). ParameterMap.matches (биом-инжекторы Lithostitched) 9.7%.
- lithostitched grid + height_filter 6.5%: stylized_rock, windswept_boulder, windswept_boulder_dense. Кандидат №2: проверка по готовой heightmap.
- Весь Java-код мода 1.6% (PeakCondition 1.5%). Fast noise 7.8%.
- Этапы: biomes 48%, noise 22%, surface 9.5%, features 8.6%, carvers 5.7%, structures 2.9%.
- ПК: RAM 14.3/15.9 ГБ, heap max 4 ГБ, msptMax 2162 мс, TPS 17.9. Ванильного профиля для сравнения нет.

## Оптимизация 2 (по профилю, 25.12): собралась, в игре работает (владелец, 26.12)
- `mixin/DensityHashMixin`: кэш hashCode в 16 record-классах density functions (ваниль + Lithostitched). Ожидаемая цель: 30% CPU воркеров (без equals меньше). Если мир/игра падает на mixin, прислать лог.
- `FlatGroundPlacement` (`taleks-better-landscape:flat_ground`) вместо lithostitched grid+height_filter в трёх placed_feature камней: читает heightmap WORLD_SURFACE_WG. Проверить, что камни на месте.
- Дальше: новый spark-профиль в тех же условиях (60 с), сравнить.

### Профиль 26.12 (GfGLZu3s1q), сравнение с ZsxSeh4sYI. Доли CPU воркеров, местность могла отличаться
- hash/equals 30.5 -> 11.8% (hash 24 -> 5.8, equals 6.5 -> 6.0). Проверка камней 6.5 -> 0. ParameterMap.matches 9.7 -> 1.1 (причина неизвестна, не наша правка).
- estimateSurfaceHeight 15 -> 32%: аквиферы ~28% (ваниль/C2ME), PeakCondition 4.1%. FNL noise ~17% self.
- Чанков загружено 458-496 против 283-290. Скорость напрямую не измерена.

## Оптимизация 3 (26.12), НЕ компилировалась и не проверялась в игре
- `mixin/SharedSurfaceHeightMixin`: estimateSurfaceHeight теперь общий для всех чанков (HeightCache), кроме blending у старых чанков. Цель: часть из 32% CPU. Рельеф должен быть тем же.
- Проверить: сборка, тот же сид даёт тот же мир (вода в пещерах, камень на склонах), новый профиль.
- Не трогали: FNL noise (~17%, меняет мир), equals (6%).

## 26.12, после профиля 6MBjGbdMOV и скриншота
- Оптимизация 3 собралась и работает: estimateSurfaceHeight 32 -> 8.9% (аквиферы 28 -> 3.3), msptMax 445 мс. Доли, не скорость.
- Исправление камней на полках (НЕ компилировалось): новый режим peak `surface_slope` (реальные блоки чанка, окно 4), обёртка вокруг `hill_terraces` и `hill_slope_rock`, порог FLAT_BELOW 0.5 в `gen_hill_slope_rock.py` (больше = меньше камня). Добавлен access widener на `chunk`.
- Проверить тот же сид: полки без камня, крутые склоны с камнем, нет полос по границам чанков. Горы (mountain_blocks, rocky_peaks) не менялись.
- 26.12, по второму скриншоту: порог ужесточён (НЕ компилировалось): камень на холмах только при перепаде 1:1 и круче по реальным блокам (`PeakMath.surfaceSlope`, соседи в 1 блоке), ступени шириной 2+ и края полок без камня. FLAT_BELOW = 1.0.
