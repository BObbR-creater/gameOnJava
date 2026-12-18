package ru.bezopyta.game;

import ru.bezopyta.engine.TextureFactory;
import java.util.ArrayList;
import java.util.List;

public class Level {
    // 21x17 тёмный офис: ресепшн слева-снизу, серверная слева-сверху,
    // архив справа-сверху, коридор посередине, кабинет CEO справа-снизу
    public final String[] map = {
            "#####################",
            "#.......#...........#",
            "#.......#...........#",
            "#.......#...........#",
            "#.......#...........#",
            "#.......#...........#",
            "####.#######.####.###",
            "#...................#",
            "#...................#",
            "###.########.########",
            "#.......#...........#",
            "#.......#...........#",
            "#.......#...........#",
            "#.......#...........#",
            "#.......#...........#",
            "#.......#...........#",
            "#####################"
    };

    public final List<Entity> entities = new ArrayList<>();
    public final float[][] patrolPath = {
            {4.5f, 7.5f}, {16.5f, 7.5f}, {16.5f, 3.5f}, {4.5f, 3.5f}
    };

    public int texWall, texWallCreepy, texFloor, texCeiling, texDoor, texDoorLocked, texMetal, texWhite;

    public Level() {
        texWall = TextureFactory.createWallTexture();
        texWallCreepy = TextureFactory.createWallCreepyTexture();
        texFloor = TextureFactory.createFloorTexture();
        texCeiling = TextureFactory.createCeilingTexture();
        texDoor = TextureFactory.createDoorTexture();
        texDoorLocked = TextureFactory.createDoorLockedTexture();
        texMetal = TextureFactory.createMetalTexture();
        texWhite = TextureFactory.createWhiteTexture();

        // Мебель и атмосфера в стартовой комнате (Ресепшн: x 1..7, z 10..15)
        addProp("desk_rec", 2.5f, 0.4f, 13.5f, 1.2f, 0.8f, 0.8f, 0);
        addProp("mon_rec", 2.5f, 0.95f, 13.3f, 0.45f, 0.35f, 0.08f, 0);
        addProp("chair_rec", 3.5f, 0.4f, 13.5f, 0.5f, 0.7f, 0.5f, 0);
        addProp("rack_1", 1.5f, 1.1f, 10.6f, 0.7f, 2.2f, 0.7f, 0);
        addProp("blood_1", 4.5f, 0.02f, 11.5f, 1.4f, 0.02f, 1.4f, 0);

        // Серверная (слева-сверху) — там лежит SQL-токен
        addProp("rack_s1", 1.5f, 1.1f, 1.6f, 0.8f, 2.2f, 0.8f, 0);
        addProp("rack_s2", 3.5f, 1.1f, 1.6f, 0.8f, 2.2f, 0.8f, 0);
        addProp("rack_s3", 5.5f, 1.1f, 1.6f, 0.8f, 2.2f, 0.8f, 0);
        entities.add(new Entity("sql", "SQL-токен", Entity.Type.ITEM, 4.5f, 0.95f, 3.5f, 0.45f, 0.45f, 0.45f));

        // Архив (справа-сверху) — там Резюме v47
        addProp("desk_arch", 14.5f, 0.4f, 2.5f, 1.4f, 0.8f, 0.9f, 0);
        addProp("mon_arch", 14.5f, 0.95f, 2.3f, 0.5f, 0.35f, 0.08f, 0);
        entities.add(new Entity("resume", "Резюме v47", Entity.Type.ITEM, 12.5f, 0.95f, 4.5f, 0.45f, 0.45f, 0.45f));

        // Кабинет менеджера (справа-снизу) — Бейдж ИИ-совместимости
        addProp("desk_mgr", 15.5f, 0.4f, 13.5f, 1.4f, 0.8f, 0.9f, 0);
        addProp("mon_mgr", 15.5f, 0.95f, 13.3f, 0.5f, 0.35f, 0.08f, 0);
        entities.add(new Entity("ai", "Бейдж ИИ-совместимости", Entity.Type.ITEM, 12.5f, 0.95f, 12.5f, 0.45f, 0.45f, 0.45f));

        // Заблокированная дверь в кабинет CEO (открывается SQL-токеном)
        Entity ceoDoor = new Entity("ceo_door", "Дверь в кабинет CEO", Entity.Type.DOOR, 14.5f, 1.3f, 9.5f, 0.95f, 2.4f, 0.25f);
        ceoDoor.locked = true;
        entities.add(ceoDoor);

        // Терминал/стол Егора в кабинете CEO (справа внизу? нет, в серверной/CEO — за дверью)
        addProp("ceo_desk", 14.5f, 0.5f, 12.5f, 1.4f, 1.0f, 0.9f, 0);
        entities.add(new Entity("ceo", "Егор (CEO NeuroTech)", Entity.Type.NPC_TERMINAL, 14.5f, 1.25f, 12.2f, 0.8f, 1.5f, 0.8f));

        // ATS-Дрон («Смотритель») в центральном коридоре
        Entity drone = new Entity("drone", "ATS-Смотритель", Entity.Type.ENEMY, 8.5f, 1.15f, 7.5f, 0.65f, 0.65f, 0.65f);
        entities.add(drone);

        // Аварийные лампы (только 4 динамических источника света)
        entities.add(new Entity("lamp_0", "Аварийная лампа", Entity.Type.LAMP, 4.5f, 2.5f, 7.5f, 0.7f, 0.06f, 0.7f));
        entities.add(new Entity("lamp_1", "Аварийная лампа", Entity.Type.LAMP, 13.5f, 2.5f, 7.5f, 0.7f, 0.06f, 0.7f));
        entities.add(new Entity("lamp_2", "Аварийная лампа", Entity.Type.LAMP, 4.5f, 2.5f, 2.5f, 0.7f, 0.06f, 0.7f));
        entities.add(new Entity("lamp_3", "Аварийная лампа", Entity.Type.LAMP, 14.5f, 2.5f, 12.5f, 0.7f, 0.06f, 0.7f));
    }

    private void addProp(String id, float x, float y, float z, float sx, float sy, float sz, float rotY) {
        Entity e = new Entity(id, "Мебель", Entity.Type.PROP, x, y, z, sx, sy, sz);
        e.rotY = rotY;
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
                if (Math.abs(x - e.x) < (e.scaleX * 0.5f + 0.22f) &&
                        Math.abs(z - e.z) < (e.scaleZ * 0.5f + 0.22f)) return true;
            }
        }
        return false;
    }
}