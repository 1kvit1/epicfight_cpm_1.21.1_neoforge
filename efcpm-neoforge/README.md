# Epic Fight x Custom Player Models Fix (efcpm) 1.1.0

Порт мода efcpm с Minecraft 1.20.1 Forge на **Minecraft 1.21.1 NeoForge**.
Разработчик: **kvit**. Исходная версия 1.20.1: Gian.

Нужные моды в игре: Epic Fight 21.17.3+ и Custom Player Models 0.6.27+ (оба для NeoForge 1.21.1).

## Сборка (GitHub Actions)
1. Залей содержимое этой папки в корень репозитория (папку `.github/workflows/build.yml` создай через Add file → Create new file).
2. Вкладка Actions → build → готовый jar в разделе Artifacts (`efcpm-1.1.0.jar`).
3. Папка `libs/` нужна только для компиляции: там лежат jar Epic Fight и CPM. В игру они не попадают.

## Что в проекте
- `compat/CpmEpicFight`   отрисовка модели CPM по скелету Epic Fight (3-е и 1-е лицо)
- `compat/CpmSkinning`    скиннинг вершин по костям, плавный сгиб у суставов
- `compat/CpmFirstPerson` отметка отрисовки рук от первого лица
- `mixin/*`               пять миксинов в CPM и Epic Fight
