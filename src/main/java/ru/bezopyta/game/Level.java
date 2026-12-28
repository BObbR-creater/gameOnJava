package ru.bezopyta.game;

import ru.bezopyta.engine.TextureFactory;
import java.util.ArrayList;
import java.util.List;

public class Level {
    public final String[] map = {
            "###################################",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "###.#####.###.#####.###.####.######",
            "#.................................#",
            "#.................................#",
            "####.#####.#####.#####.#####.######",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "#.......#.........#........#......#",
            "###################################"
    };

    public final List<Entity> entities = new ArrayList<>();
    public final List<float[]> wallTiles = new ArrayList<>();

    public final float[][] patrolPath = {
            {31.5f, 8.5f},
            {28.5f, 8.5f},
            {28.5f, 11.5f},
            {28.5f, 8.5f},
            {22.5f, 8.5f},
            {22.5f, 11.5f},
            {22.5f, 8.5f},
            {16.5f, 8.5f},
            {16.5f, 11.5f},
            {16.5f, 8.5f},
            {10.5f, 8.5f},
            {10.5f, 11.5f},
            {10.5f, 8.5f},
            {4.5f, 8.5f},
            {4.5f, 11.5f},
            {4.5f, 8.5f}
    };

    public int texWall, texWallCreepy, texFloor, texCeiling, texDoor, texDoorLocked, texMetal, texLocker, texWhite;
    public int texSql, texResume, texAi;

    public Level() {
        for (int z = 0; z < map.length; z++) {
            for (int x = 0; x < map[0].length(); x++) {
                if (map[z].charAt(x) == '#') {
                    wallTiles.add(new float[]{x + 0.5f, z + 0.5f});
                }
            }
        }

        texWall = TextureFactory.createWallTexture();
        texWallCreepy = TextureFactory.createWallCreepyTexture();
        texFloor = TextureFactory.createFloorTexture();
        texCeiling = TextureFactory.createCeilingTexture();
        texDoor = TextureFactory.createDoorTexture();
        texDoorLocked = TextureFactory.createDoorLockedTexture();
        texMetal = TextureFactory.createMetalTexture();
        texLocker = TextureFactory.createLockerTexture();
        texWhite = TextureFactory.createWhiteTexture();

        // Уникальные текстуры предметов
        texSql = TextureFactory.createSqlTokenTexture();
        texResume = TextureFactory.createResumeTexture();
        texAi = TextureFactory.createAiBadgeTexture();

        // Ресепшн
        addProp("desk_rec", 2.5f, 0.4f, 15.5f, 1.2f, 0.8f, 0.8f, 0);
        addProp("mon_rec", 2.5f, 0.95f, 15.3f, 0.45f, 0.35f, 0.08f, 0);
        addProp("chair_rec", 3.5f, 0.4f, 15.5f, 0.5f, 0.7f, 0.5f, 0);
        addProp("blood_rec", 4.5f, 0.02f, 17.5f, 1.6f, 0.02f, 1.6f, 0);

        // Серверная (SQL-токен)
        addProp("rack_s1", 1.5f, 1.1f, 1.6f, 0.8f, 2.2f, 0.8f, 0);
        addProp("rack_s2", 3.5f, 1.1f, 1.6f, 0.8f, 2.2f, 0.8f, 0);
        addProp("rack_s3", 5.5f, 1.1f, 1.6f, 0.8f, 2.2f, 0.8f, 0);
        entities.add(new Entity("sql", "SQL-токен", Entity.Type.ITEM, 4.5f, 0.95f, 4.5f, 0.55f, 0.55f, 0.55f));

        // Архив (Резюме v47)
        addProp("desk_arch", 13.5f, 0.4f, 2.5f, 1.4f, 0.8f, 0.9f, 0);
        addProp("mon_arch", 13.5f, 0.95f, 2.3f, 0.5f, 0.35f, 0.08f, 0);
        entities.add(new Entity("resume", "Резюме v47", Entity.Type.ITEM, 13.5f, 0.95f, 5.0f, 0.55f, 0.55f, 0.55f));

        // Отдел кадров (Бейдж ИИ-совместимости)
        addProp("desk_hr1", 11.5f, 0.4f, 14.5f, 1.2f, 0.8f, 0.8f, 0);
        addProp("mon_hr1", 11.5f, 0.95f, 14.3f, 0.45f, 0.35f, 0.08f, 0);
        addProp("desk_hr2", 15.5f, 0.4f, 16.5f, 1.2f, 0.8f, 0.8f, 0);
        entities.add(new Entity("ai", "Бейдж ИИ-совместимости", Entity.Type.ITEM, 13.5f, 0.95f, 18.5f, 0.55f, 0.55f, 0.55f));

        // Склад
        addProp("rack_w1", 20.5f, 1.1f, 16.5f, 0.8f, 2.2f, 0.8f, 0);
        addProp("rack_w2", 24.5f, 1.1f, 16.5f, 0.8f, 2.2f, 0.8f, 0);
        addProp("blood_w1", 22.5f, 0.02f, 18.5f, 1.5f, 0.02f, 1.5f, 0);

        // Переговорная
        addProp("desk_br", 29.5f, 0.4f, 15.5f, 1.4f, 0.8f, 0.9f, 0);
        addProp("blood_br", 30.5f, 0.02f, 18.5f, 1.5f, 0.02f, 1.5f, 0);

        // Кабинет менеджера
        addProp("desk_mgr", 22.5f, 0.4f, 2.5f, 1.4f, 0.8f, 0.9f, 0);
        addProp("mon_mgr", 22.5f, 0.95f, 2.3f, 0.5f, 0.35f, 0.08f, 0);

        // Кабинет CEO
        addProp("ceo_desk", 30.5f, 0.5f, 2.5f, 1.4f, 1.0f, 0.9f, 0);
        entities.add(new Entity("ceo", "Егор (CEO NeuroTech)", Entity.Type.NPC_TERMINAL, 30.5f, 1.25f, 2.2f, 0.8f, 1.5f, 0.8f));

        Entity ceoDoor = new Entity("ceo_door", "Дверь в кабинет CEO", Entity.Type.DOOR, 28.5f, 1.3f, 7.5f, 0.95f, 2.4f, 0.25f);
        ceoDoor.locked = true;
        entities.add(ceoDoor);

        // Шкафчики
        addLocker("locker_1", 1.5f, 13.5f);
        addLocker("locker_2", 6.5f, 19.5f);
        addLocker("locker_3", 9.5f, 13.5f);
        addLocker("locker_4", 16.5f, 20.5f);
        addLocker("locker_5", 19.5f, 13.5f);
        addLocker("locker_6", 24.5f, 20.5f);
        addLocker("locker_7", 31.5f, 20.5f);
        addLocker("locker_8", 9.5f, 2.5f);
        addLocker("locker_9", 16.5f, 2.5f);
        addLocker("locker_10", 25.5f, 2.5f);

        // ATS-Смотритель
        Entity drone = new Entity("drone", "ATS-Смотритель", Entity.Type.ENEMY, 23.5f, 1.15f, 8.5f, 0.65f, 0.65f, 0.65f);
        drone.droneYaw = 0f;
        drone.patrolIndex = 0;
        entities.add(drone);

        // Лампы
        entities.add(new Entity("lamp_0", "Лампа", Entity.Type.LAMP, 5.5f, 2.5f, 8.5f, 0.7f, 0.06f, 0.7f));
        entities.add(new Entity("lamp_1", "Лампа", Entity.Type.LAMP, 17.5f, 2.5f, 8.5f, 0.7f, 0.06f, 0.7f));
        entities.add(new Entity("lamp_2", "Лампа", Entity.Type.LAMP, 29.5f, 2.5f, 8.5f, 0.7f, 0.06f, 0.7f));
        entities.add(new Entity("lamp_3", "Лампа", Entity.Type.LAMP, 13.5f, 2.5f, 15.5f, 0.7f, 0.06f, 0.7f));
    }

    private void addProp(String id, float x, float y, float z, float sx, float sy, float sz, float rotY) {
        Entity e = new Entity(id, "Мебель", Entity.Type.PROP, x, y, z, sx, sy, sz);
        e.rotY = rotY;
        entities.add(e);
    }

    private void addLocker(String id, float x, float z) {
        Entity e = new Entity(id, "Шкафчик (укрытие)", Entity.Type.HIDING_SPOT, x, 1.25f, z, 0.85f, 2.3f, 0.75f);
        entities.add(e);
    }

    public boolean isWall(int cx, int cz) {
        if (cz < 0 || cz >= map.length || cx < 0 || cx >= map[0].length()) return true;
        return map[cz].charAt(cx) == '#';
    }

    public boolean isBlockedByPropOrDoor(float x, float z) {
        for (Entity e : entities) {
            if (e.type == Entity.Type.DOOR && e.active && !e.open) {
                if (Math.abs(x - e.x) < 0.65f && Math.abs(z - e.z) < 0.65f) return true;
            }
            if (e.type == Entity.Type.PROP && e.scaleY > 0.2f) {
                if (Math.abs(x - e.x) < (e.scaleX * 0.5f + 0.20f) &&
                        Math.abs(z - e.z) < (e.scaleZ * 0.5f + 0.20f)) return true;
            }
        }
        return false;
    }

    public boolean isBlockedForDrone(float x, float z) {
        for (Entity e : entities) {
            if (e.type == Entity.Type.DOOR && e.active && !e.open) {
                if (Math.abs(x - e.x) < 0.55f && Math.abs(z - e.z) < 0.55f) return true;
            }
        }
        return false;
    }

    public boolean hasLineOfSight(float x1, float z1, float x2, float z2) {
        float dx = x2 - x1;
        float dz = z2 - z1;
        float dist = (float) Math.hypot(dx, dz);
        if (dist < 0.001f) return true;

        float step = 0.22f;
        float steps = dist / step;
        for (int i = 1; i < steps; i++) {
            float t = i / steps;
            float cx = x1 + dx * t;
            float cz = z1 + dz * t;
            if (isWall((int) cx, (int) cz)) return false;
        }
        return true;
    }
}