package ru.bezopyta.game;

import org.joml.Vector3f;
import ru.bezopyta.engine.HudOverlay;
import ru.bezopyta.engine.Renderer;
import ru.bezopyta.engine.SoundEngine;
import ru.bezopyta.engine.Window;

import java.awt.*;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Random;
import static org.lwjgl.glfw.GLFW.*;

public class Game {
    private enum State { INTRO, PLAYING, JUMPSCARE, ENDING }

    private final Window window;
    private final Renderer renderer;
    private final HudOverlay hud;
    private final SoundEngine sound;
    private final Level level;
    private final Player player;
    private final Random rnd = new Random();

    private State state = State.INTRO;
    private float time = 0f;
    private boolean ePressedLast = false;
    private boolean enterPressedLast = false;
    private String message = "";
    private float messageTimer = 0f;

    private float jumpscareTimer = 0f;
    private String jumpscareReason = "";
    private String endingTitle = "";
    private String endingText = "";
    private float tensionSmoothed = 0f;
    private float cameraShake = 0f;

    // Для BFS
    private final int[][] bfsParentX = new int[35][25];
    private final int[][] bfsParentZ = new int[35][25];
    private final boolean[][] bfsVisited = new boolean[35][25];

    public Game(Window window) {
        this.window = window;
        this.renderer = new Renderer(window.getWidth(), window.getHeight());
        this.hud = new HudOverlay(window.getWidth(), window.getHeight());
        this.sound = new SoundEngine();
        this.level = new Level();
        this.player = new Player();
    }

    public void update(float dt) {
        if (window.shouldClose()) return;
        time += dt;

        boolean enterDown = window.isKeyDown(GLFW_KEY_ENTER);
        boolean enterJust = enterDown && !enterPressedLast;
        enterPressedLast = enterDown;

        if (window.isKeyDown(GLFW_KEY_ESCAPE)) {
            sound.stop();
            window.requestClose();
            return;
        }

        if (state == State.INTRO) {
            if (enterJust || window.isKeyDown(GLFW_KEY_SPACE)) {
                state = State.PLAYING;
                showMessage("03:14 AM // Найдите 3 документа. Прячьтесь в шкафчиках (E), если дрон близко!");
            }
            render();
            return;
        }

        if (state == State.JUMPSCARE) {
            jumpscareTimer -= dt;
            cameraShake = 0.14f;
            if (jumpscareTimer <= 0f) {
                state = State.ENDING;
            }
            render();
            return;
        }

        if (state == State.ENDING) {
            if (enterJust) {
                sound.stop();
                window.requestClose();
                return;
            }
            render();
            return;
        }

        // --- ИГРОВОЙ ПРОЦЕСС ---
        if (messageTimer > 0) messageTimer -= dt;
        cameraShake *= 0.88f;

        // Мышь (в укрытии можно осматриваться)
        float dx = window.consumeMouseDeltaX();
        float dy = window.consumeMouseDeltaY();
        float sens = 0.0022f;
        player.yaw += dx * sens;
        player.pitch += dy * sens;
        player.pitch = Math.max(-1.15f, Math.min(1.15f, player.pitch));

        // Движение (блокируется в укрытии)
        if (!player.isHiding) {
            float moveSpeed = 2.9f;
            float forward = 0, strafe = 0;
            if (window.isKeyDown(GLFW_KEY_W)) forward += 1;
            if (window.isKeyDown(GLFW_KEY_S)) forward -= 1;
            if (window.isKeyDown(GLFW_KEY_D)) strafe += 1;
            if (window.isKeyDown(GLFW_KEY_A)) strafe -= 1;

            float len = (float) Math.sqrt(forward * forward + strafe * strafe);
            if (len > 0) {
                forward /= len;
                strafe /= len;
                float cos = (float) Math.cos(player.yaw);
                float sin = (float) Math.sin(player.yaw);
                float dxMove = (cos * forward - sin * strafe) * moveSpeed * dt;
                float dzMove = (sin * forward + cos * strafe) * moveSpeed * dt;

                float prevX = player.position.x;
                float prevZ = player.position.z;
                tryMove(dxMove, 0);
                tryMove(0, dzMove);

                float moved = (float) Math.hypot(player.position.x - prevX, player.position.z - prevZ);
                player.stepDistance += moved;
                player.bobTimer += dt * 8.5f;
                if (player.stepDistance > 1.65f) {
                    player.stepDistance = 0f;
                    sound.triggerStep();
                }
            } else {
                player.bobTimer = 0;
            }
        } else {
            player.bobTimer = 0;
        }

        updateDrone(dt);

        // Взаимодействие (E)
        boolean eDown = window.isKeyDown(GLFW_KEY_E);
        if (eDown && !ePressedLast) {
            interact();
        }
        ePressedLast = eDown;

        render();
    }

    // ============================================================
    // ИИ ATS-СМОТРИТЕЛЯ: Патруль -> Зрение -> Погоня -> Поиск
    // ============================================================
    private void updateDrone(float dt) {
        Entity drone = null;
        for (Entity e : level.entities) {
            if (e.type == Entity.Type.ENEMY && e.active) {
                drone = e;
                break;
            }
        }
        if (drone == null) return;

        float dist = drone.distanceTo(player.position.x, player.position.z);

        // Если дрон увидел, как игрок залез в шкафчик — он бежит прямо к шкафчику
        if (drone.sawPlayerHide) {
            float dx = player.position.x - drone.x;
            float dz = player.position.z - drone.z;
            float l = (float) Math.hypot(dx, dz);
            if (l > 0.6f) {
                moveDroneTowardsGrid(drone, player.position.x, player.position.z, 3.0f, dt);
            } else {
                triggerJumpscare("ДРОН УВИДЕЛ, КАК ВЫ ПРЯТАЛИСЬ!", "Вы попытались спрятаться на глазах у ATS-Смотрителя.\nОн открыл шкафчик и вынес вердикт: ОТКЛОНЕНО.");
                return;
            }
            return;
        }

        boolean seesPlayer = canDroneSeePlayer(drone);

        if (seesPlayer) {
            drone.lastSeenX = player.position.x;
            drone.lastSeenZ = player.position.z;
            drone.lostSightTimer = 0f;
            if (drone.droneState != Entity.DroneState.CHASE) {
                drone.droneState = Entity.DroneState.CHASE;
                showMessage("ВНИМАНИЕ: ATS-Смотритель заметил вас!");
            }
        } else if (drone.droneState == Entity.DroneState.CHASE) {
            drone.lostSightTimer += dt;
            if (drone.lostSightTimer > 4.2f) {
                drone.droneState = Entity.DroneState.SEARCH;
                drone.searchTimer = 2.2f;
            }
        }

        switch (drone.droneState) {
            case PATROL -> {
                drone.alertLevel = Math.max(0f, drone.alertLevel - dt * 0.8f);
                float[] wp = level.patrolPath[drone.patrolIndex % level.patrolPath.length];
                float wDist = (float) Math.hypot(wp[0] - drone.x, wp[1] - drone.z);
                if (wDist < 0.45f) {
                    drone.patrolIndex = (drone.patrolIndex + 1) % level.patrolPath.length;
                } else {
                    moveDroneTowardsGrid(drone, wp[0], wp[1], 1.55f, dt);
                }
            }
            case CHASE -> {
                drone.alertLevel = Math.min(1f, drone.alertLevel + dt * 2.5f);
                moveDroneTowardsGrid(drone, drone.lastSeenX, drone.lastSeenZ, 2.45f, dt);
            }
            case SEARCH -> {
                drone.alertLevel = Math.max(0.3f, drone.alertLevel - dt * 0.3f);
                float sDist = (float) Math.hypot(drone.lastSeenX - drone.x, drone.lastSeenZ - drone.z);
                if (sDist > 0.5f) {
                    moveDroneTowardsGrid(drone, drone.lastSeenX, drone.lastSeenZ, 1.9f, dt);
                } else {
                    drone.searchTimer -= dt;
                    drone.droneYaw += dt * 2.2f; // Осматривается по сторонам
                    if (drone.searchTimer <= 0f) {
                        drone.droneState = Entity.DroneState.PATROL;
                    }
                }
            }
        }

        drone.y = 1.15f + (float) Math.sin(time * 3.2f) * 0.08f;

        tensionSmoothed += (drone.alertLevel - tensionSmoothed) * Math.min(1f, dt * 4f);
        sound.setTension(tensionSmoothed);

        // Поимка игрока в открытую
        if (!player.isHiding && dist < 0.72f && drone.droneState == Entity.DroneState.CHASE) {
            triggerJumpscare("ATS-СМОТРИТЕЛЬ НАСТИГ ВАС!",
                    "ATS-Смотритель засёк вас в коридоре.\nВаше резюме признано нерелевантным.\nАккаунт на HH.ru заблокирован навсегда.");
        }
    }

    private boolean canDroneSeePlayer(Entity drone) {
        if (player.isHiding) return false; // Если спрятался незаметно — дрон не видит

        float dx = player.position.x - drone.x;
        float dz = player.position.z - drone.z;
        float dist = (float) Math.hypot(dx, dz);

        if (dist > 12.0f) return false;
        if (!level.hasLineOfSight(drone.x, drone.z, player.position.x, player.position.z)) return false;

        // Вблизи (2.3 м) дрон чувствует игрока даже со спины
        if (dist < 2.3f) return true;

        // Конус зрения (110 градусов, половинный угол 55 => cos ~ 0.57)
        float fx = (float) Math.cos(drone.droneYaw);
        float fz = (float) Math.sin(drone.droneYaw);
        float dot = (dx * fx + dz * fz) / dist;
        return dot > 0.55f;
    }

    // Обход стен по сетке через BFS (поиск кратчайшего пути)
    private void moveDroneTowardsGrid(Entity drone, float targetX, float targetZ, float speed, float dt) {
        int sx = (int) drone.x;
        int sz = (int) drone.z;
        int tx = (int) targetX;
        int tz = (int) targetZ;

        if (sx == tx && sz == tz) {
            steerDirect(drone, targetX, targetZ, speed, dt);
            return;
        }

        // BFS
        for (boolean[] row : bfsVisited) Arrays.fill(row, false);
        ArrayDeque<int[]> q = new ArrayDeque<>();
        q.add(new int[]{sx, sz});
        bfsVisited[sx][sz] = true;
        bfsParentX[sx][sz] = -1;
        bfsParentZ[sx][sz] = -1;

        int[] dxs = {1, -1, 0, 0};
        int[] dzs = {0, 0, 1, -1};
        boolean found = false;

        while (!q.isEmpty() && !found) {
            int[] cur = q.poll();
            int cx = cur[0], cz = cur[1];
            if (cx == tx && cz == tz) {
                found = true;
                break;
            }
            for (int i = 0; i < 4; i++) {
                int nx = cx + dxs[i];
                int nz = cz + dzs[i];
                if (nx < 0 || nx >= 35 || nz < 0 || nz >= 23) continue;
                if (bfsVisited[nx][nz] || level.isWall(nx, nz)) continue;
                // Не ходить сквозь закрытую дверь CEO
                if (isClosedDoorTile(nx, nz)) continue;
                bfsVisited[nx][nz] = true;
                bfsParentX[nx][nz] = cx;
                bfsParentZ[nx][nz] = cz;
                q.add(new int[]{nx, nz});
            }
        }

        float stepTargetX = targetX;
        float stepTargetZ = targetZ;

        if (found) {
            int cx = tx, cz = tz;
            while (bfsParentX[cx][cz] != -1 && !(bfsParentX[cx][cz] == sx && bfsParentZ[cx][cz] == sz)) {
                cx = bfsParentX[cx][cz];
                cz = bfsParentZ[cx][cz];
            }
            stepTargetX = cx + 0.5f;
            stepTargetZ = cz + 0.5f;
        }

        steerDirect(drone, stepTargetX, stepTargetZ, speed, dt);
    }

    private boolean isClosedDoorTile(int cx, int cz) {
        for (Entity e : level.entities) {
            if (e.type == Entity.Type.DOOR && e.active && !e.open) {
                if ((int) e.x == cx && (int) e.z == cz) return true;
            }
        }
        return false;
    }

    private void steerDirect(Entity e, float tx, float tz, float speed, float dt) {
        float dx = tx - e.x;
        float dz = tz - e.z;
        float l = (float) Math.hypot(dx, dz);
        if (l < 0.02f) return;

        float vx = (dx / l) * speed * dt;
        float vz = (dz / l) * speed * dt;
        float desiredYaw = (float) Math.atan2(dz, dx);
        e.droneYaw = lerpAngle(e.droneYaw, desiredYaw, Math.min(1f, dt * 6f));

        moveEntityWithWalls(e, vx, 0);
        moveEntityWithWalls(e, 0, vz);
    }

    private float lerpAngle(float a, float b, float t) {
        float diff = b - a;
        while (diff > Math.PI) diff -= (float) (2 * Math.PI);
        while (diff < -Math.PI) diff += (float) (2 * Math.PI);
        return a + diff * t;
    }

    private void moveEntityWithWalls(Entity e, float dx, float dz) {
        float nx = e.x + dx;
        float nz = e.z + dz;
        float r = 0.30f;

        if (!level.isWall((int) (nx + r), (int) e.z) &&
                !level.isWall((int) (nx - r), (int) e.z) &&
                !level.isWall((int) nx, (int) (e.z + r)) &&
                !level.isWall((int) nx, (int) (e.z - r)) &&
                !level.isBlockedByPropOrDoor(nx, e.z)) {
            e.x = nx;
        }

        if (!level.isWall((int) e.x, (int) (nz + r)) &&
                !level.isWall((int) e.x, (int) (nz - r)) &&
                !level.isWall((int) (e.x + r), (int) nz) &&
                !level.isWall((int) (e.x - r), (int) nz) &&
                !level.isBlockedByPropOrDoor(e.x, nz)) {
            e.z = nz;
        }
    }

    private void tryMove(float dx, float dz) {
        float nx = player.position.x + dx;
        float nz = player.position.z + dz;
        float r = 0.26f;

        if (!level.isWall((int) (nx + r), (int) player.position.z) &&
                !level.isWall((int) (nx - r), (int) player.position.z) &&
                !level.isWall((int) nx, (int) (player.position.z + r)) &&
                !level.isWall((int) nx, (int) (player.position.z - r)) &&
                !level.isBlockedByPropOrDoor(nx, player.position.z)) {
            player.position.x = nx;
        }

        if (!level.isWall((int) player.position.x, (int) (nz + r)) &&
                !level.isWall((int) player.position.x, (int) (nz - r)) &&
                !level.isWall((int) (player.position.x + r), (int) nz) &&
                !level.isWall((int) (player.position.x - r), (int) nz) &&
                !level.isBlockedByPropOrDoor(player.position.x, nz)) {
            player.position.z = nz;
        }
    }

    private void interact() {
        // Если уже сидим в шкафчике — E выпускает наружу
        if (player.isHiding) {
            Entity drone = getActiveDrone();
            if (drone != null && drone.sawPlayerHide) {
                triggerJumpscare("ДРОН ЖДАЛ ВАС СНАРУЖИ!", "Вы попытались выйти из шкафчика, пока ATS-Смотритель караулил снаружи.");
                return;
            }
            if (drone != null && drone.distanceTo(player.position.x, player.position.z) < 4.5f && canDroneSeePlayerUnhidden(drone)) {
                triggerJumpscare("ВАС УВИДЕЛИ ПРИ ВЫХОДЕ!", "Вы вышли из шкафчика прямо перед объективом ATS-Смотрителя.");
                return;
            }
            player.isHiding = false;
            player.hidingSpotId = null;
            showMessage("Вы вышли из шкафчика.");
            return;
        }

        Entity nearest = null;
        float bestDist = 1.65f;

        for (Entity e : level.entities) {
            if (!e.active) continue;
            if (e.type == Entity.Type.ENEMY || e.type == Entity.Type.LAMP || e.type == Entity.Type.PROP) continue;
            if (e.type == Entity.Type.ITEM && player.hasItem(e.id)) continue;
            if (e.type == Entity.Type.DOOR && e.open) continue;

            float d = e.distanceTo(player.position.x, player.position.z);
            if (d < bestDist) {
                bestDist = d;
                nearest = e;
            }
        }

        if (nearest == null) return;

        if (nearest.type == Entity.Type.HIDING_SPOT) {
            Entity drone = getActiveDrone();
            // Если дрон видит игрока в момент, когда он залезает в шкафчик — смерть!
            if (drone != null && (canDroneSeePlayerUnhidden(drone) || (drone.droneState == Entity.DroneState.CHASE && drone.distanceTo(player.position.x, player.position.z) < 8.5f && level.hasLineOfSight(drone.x, drone.z, player.position.x, player.position.z)))) {
                drone.sawPlayerHide = true;
                triggerJumpscare("ОН УВИДЕЛ, КАК ВЫ ПРЯЧЕТЕСЬ!",
                        "ATS-Смотритель заметил, как вы нырнули в шкафчик.\nСкрытность не сработала.");
                return;
            }
            player.isHiding = true;
            player.hidingSpotId = nearest.id;
            player.position.x = nearest.x;
            player.position.z = nearest.z;
            // Разворачиваем игрока лицом наружу (в сторону прохода)
            showMessage("Вы спрятались в шкафчике. [E] — выйти");
        } else if (nearest.type == Entity.Type.ITEM) {
            player.inventory.add(nearest.id);
            nearest.active = false;
            sound.triggerPickup();
            showMessage("Подобрано: " + nearest.name);
        } else if (nearest.type == Entity.Type.DOOR) {
            if (nearest.locked) {
                if (player.hasItem("sql")) {
                    nearest.locked = false;
                    nearest.open = true;
                    nearest.active = false;
                    sound.triggerDoor();
                    showMessage("SQL-токен принят. Дверь в кабинет CEO открыта!");
                } else {
                    showMessage("ЗАБЛОКИРОВАНО. Требуется SQL-токен.");
                }
            } else {
                nearest.open = true;
                nearest.active = false;
                sound.triggerDoor();
            }
        } else if (nearest.type == Entity.Type.NPC_TERMINAL) {
            if (!player.hasItem("resume") || !player.hasItem("sql") || !player.hasItem("ai")) {
                showMessage("Егор: Сначала собери все 3 документа (Резюме, SQL, Бейдж ИИ).");
            } else {
                state = State.ENDING;
                endingTitle = "СОБЕСЕДОВАНИЕ С ЕГОРОМ";
                endingText = "Егор: «Слушай, ты нам подходишь. Оффер: 15 000 ₽, подвал, 6 месяцев испытательного.\n"
                        + "Но у нас крутая культура!»\n\n"
                        + "[1] Принять оффер (15 000 ₽)\n"
                        + "[2] Отказаться и уйти в снег на HH.ru";
            }
        }
    }

    private boolean canDroneSeePlayerUnhidden(Entity drone) {
        float dx = player.position.x - drone.x;
        float dz = player.position.z - drone.z;
        float dist = (float) Math.hypot(dx, dz);
        if (dist > 12.0f) return false;
        if (!level.hasLineOfSight(drone.x, drone.z, player.position.x, player.position.z)) return false;
        if (dist < 2.3f) return true;
        float fx = (float) Math.cos(drone.droneYaw);
        float fz = (float) Math.sin(drone.droneYaw);
        float dot = (dx * fx + dz * fz) / dist;
        return dot > 0.55f;
    }

    private Entity getActiveDrone() {
        for (Entity e : level.entities) {
            if (e.type == Entity.Type.ENEMY && e.active) return e;
        }
        return null;
    }

    private void triggerJumpscare(String reason, String endingMessage) {
        Entity drone = getActiveDrone();
        if (drone != null) drone.active = false;
        state = State.JUMPSCARE;
        jumpscareTimer = 1.6f;
        jumpscareReason = reason;
        endingTitle = "КОНЦОВКА: ОТКЛОНЁН";
        endingText = endingMessage;
        sound.triggerScare();
    }

    private void showMessage(String m) {
        message = m;
        messageTimer = 3.8f;
    }

    private void render() {
        if (window.shouldClose()) return;

        Vector3f camDir = new Vector3f(
                (float) (Math.cos(player.pitch) * Math.cos(player.yaw)),
                (float) Math.sin(player.pitch),
                (float) (Math.cos(player.pitch) * Math.sin(player.yaw))
        );

        float bobY = (float) Math.sin(player.bobTimer) * 0.045f;
        Vector3f dronePos = new Vector3f(0, -100, 0);
        float droneAlert = 0f;
        for (Entity e : level.entities) {
            if (e.type == Entity.Type.ENEMY && e.active) {
                dronePos.set(e.x, e.y + 0.25f, e.z);
                droneAlert = e.alertLevel;
            }
        }

        Vector3f[] lampPositions = new Vector3f[4];
        int li = 0;
        for (Entity e : level.entities) {
            if (e.type == Entity.Type.LAMP && li < 4) {
                lampPositions[li++] = new Vector3f(e.x, e.y, e.z);
            }
        }

        renderer.beginFrame(player.position, camDir, bobY + cameraShake, time, dronePos, droneAlert, lampPositions);

        // Пол и потолок под размер 35x23
        renderer.drawBox(17.5f, -0.05f, 11.5f, 35f, 0.1f, 23f, 0, level.texFloor, 1, 1, 1, false);
        renderer.drawBox(17.5f, 2.65f, 11.5f, 35f, 0.1f, 23f, 0, level.texCeiling, 1, 1, 1, false);

        // Стены
        for (int z = 0; z < level.map.length; z++) {
            for (int x = 0; x < level.map[0].length(); x++) {
                if (level.map[z].charAt(x) == '#') {
                    int tex = ((x + z) % 5 == 0) ? level.texWallCreepy : level.texWall;
                    renderer.drawBox(x + 0.5f, 1.3f, z + 0.5f, 1f, 2.6f, 1f, 0, tex, 1, 1, 1, false);
                }
            }
        }

        // Сущности
        for (Entity e : level.entities) {
            if (!e.active && e.type != Entity.Type.LAMP) continue;

            switch (e.type) {
                case LAMP -> renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, 0, level.texWhite, 1.0f, 0.9f, 0.65f, true);

                case ITEM -> renderer.drawBox(e.x, e.y + (float) Math.sin(time * 3.2f + e.x) * 0.1f, e.z,
                        e.scaleX, e.scaleY, e.scaleZ, time * 80f, level.texWhite, 0.15f, 0.95f, 1.0f, true);

                case DOOR -> {
                    int tex = e.locked ? level.texDoorLocked : level.texDoor;
                    renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, 0, tex, 1, 1, 1, false);
                }

                case HIDING_SPOT -> {
                    renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, 0, level.texLocker, 1, 1, 1, false);
                }

                case PROP -> {
                    String id = e.id;
                    if (id.startsWith("mon_")) {
                        renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, e.rotY, level.texWhite, 0.1f, 0.85f, 0.35f, true);
                    } else if (id.startsWith("rack_")) {
                        renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, e.rotY, level.texMetal, 1, 1, 1, false);
                    } else if (id.startsWith("blood_")) {
                        renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, e.rotY, level.texFloor, 1.2f, 0.2f, 0.2f, false);
                    } else {
                        renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, e.rotY, level.texDoor, 0.8f, 0.8f, 0.8f, false);
                    }
                }

                case NPC_TERMINAL -> {
                    renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, 0, level.texMetal, 0.7f, 0.7f, 0.75f, false);
                    renderer.drawBox(e.x, e.y + 0.45f, e.z - 0.35f, 0.55f, 0.3f, 0.08f, 0, level.texWhite, 0.95f, 0.1f, 0.1f, true);
                }

                case ENEMY -> {
                    float hover = e.y;
                    float scanPulse = 0.7f + 0.3f * (float) Math.sin(time * 12f);
                    float yawDeg = (float) Math.toDegrees(e.droneYaw);
                    renderer.drawBox(e.x, hover, e.z, 0.55f, 0.55f, 0.55f, yawDeg + time * 25f, level.texMetal, 0.35f, 0.35f, 0.4f, false);
                    renderer.drawBox(e.x, hover + 0.42f, e.z, 0.08f, 0.35f, 0.08f, 0, level.texMetal, 0.2f, 0.2f, 0.25f, false);
                    renderer.drawBox(e.x - 0.36f, hover - 0.1f, e.z, 0.14f, 0.32f, 0.14f, time * 90f, level.texMetal, 0.25f, 0.25f, 0.3f, false);
                    renderer.drawBox(e.x + 0.36f, hover - 0.1f, e.z, 0.14f, 0.32f, 0.14f, -time * 90f, level.texMetal, 0.25f, 0.25f, 0.3f, false);

                    // Глаз-прожектор с учётом направления взгляда дрона
                    float eyeX = e.x + (float) Math.cos(e.droneYaw) * 0.24f;
                    float eyeZ = e.z + (float) Math.sin(e.droneYaw) * 0.24f;
                    float eyeGlow = (0.6f + e.alertLevel * 0.4f) * scanPulse;
                    renderer.drawBox(eyeX, hover + 0.05f, eyeZ, 0.28f, 0.16f, 0.28f, yawDeg, level.texWhite, 1.0f * eyeGlow, 0.05f, 0.03f, true);
                }
            }
        }
        renderer.endFrame();

        // --- HUD ---
        Graphics2D g = hud.begin();
        int W = window.getWidth();
        int H = window.getHeight();

        if (state == State.INTRO) {
            g.setColor(new Color(0, 0, 0));
            g.fillRect(0, 0, W, H);

            g.setColor(new Color(180, 20, 20, 45));
            g.setFont(new Font("Monospaced", Font.BOLD, 38));
            g.drawString("NEUROTECH CORP // PROTOCOL 2027", 140, 120);

            g.setColor(new Color(220, 220, 220));
            g.setFont(new Font("Arial", Font.BOLD, 24));
            g.drawString("ВРЕМЯ: 03:14 AM. ОФИС ПУСТ.", 140, 195);

            g.setFont(new Font("Arial", Font.PLAIN, 18));
            String[] introLines = {
                    "Вы — выпускник техникума по специальности «Информационные системы и программирование».",
                    "Вам пришло письмо: «Вы приняты на стажировку в NeuroTech. Явитесь ночью».",
                    "Внутри никого нет. Свет мигает. По громкой связи звучит голос NeuroHR 3000:",
                    "",
                    "«Соберите 3 документа:",
                    "  1) SQL-токен (Серверная — верх-лево)",
                    "  2) Резюме v47 (Архив — верх-центр)",
                    "  3) Бейдж ИИ-совместимости (Отдел кадров — низ-центр)",
                    "Затем откройте дверь CEO (верх-право, нужен SQL-токен) и встретьтесь с Егором.",
                    "",
                    "ВНИМАНИЕ: Коридоры патрулирует ATS-Смотритель. У него узкий конус зрения.",
                    "Если он вас не видит — заберитесь в металлический шкафчик (клавиша E).",
                    "НЕ ПРЯЧЬТЕСЬ, ЕСЛИ ОН СМОТРИТ НА ВАС — ОН УБЬЁТ!»"
            };
            g.setColor(new Color(190, 190, 190));
            for (int i = 0; i < introLines.length; i++) {
                g.drawString(introLines[i], 140, 250 + i * 28);
            }

            g.setColor(Color.YELLOW);
            g.setFont(new Font("Arial", Font.BOLD, 22));
            g.drawString(">> НАЖМИТЕ ENTER, ЧТОБЫ НАЧАТЬ СТАЖИРОВКУ <<", 140, H - 80);
        } else if (state == State.JUMPSCARE) {
            int flicker = rnd.nextInt(120);
            g.setColor(new Color(120 + flicker, 0, 0, 210));
            g.fillRect(0, 0, W, H);

            g.setColor(Color.BLACK);
            g.fillOval(W / 2 - 180, H / 2 - 140, 360, 280);
            g.setColor(new Color(255, 20, 20));
            g.fillOval(W / 2 - 90, H / 2 - 60, 180, 120);
            g.setColor(Color.WHITE);
            g.fillOval(W / 2 - 25, H / 2 - 25, 50, 50);

            g.setColor(Color.WHITE);
            g.setFont(new Font("Monospaced", Font.BOLD, 42));
            g.drawString("ATS_DRONE: " + jumpscareReason, 120, 100);

            for (int y = 0; y < H; y += 12) {
                if (rnd.nextInt(8) == 0) {
                    g.setColor(new Color(255, 255, 255, 70));
                    g.fillRect(0, y, W, 3);
                }
            }
        } else if (state == State.ENDING) {
            g.setColor(new Color(0, 0, 0, 245));
            g.fillRect(0, 0, W, H);
            g.setColor(Color.RED);
            g.setFont(new Font("Arial", Font.BOLD, 40));
            FontMetrics fm = g.getFontMetrics();
            g.drawString(endingTitle, (W - fm.stringWidth(endingTitle)) / 2, H / 2 - 120);

            g.setColor(Color.WHITE);
            g.setFont(new Font("Arial", Font.PLAIN, 20));
            String[] lines = endingText.split("\n");
            for (int i = 0; i < lines.length; i++) {
                FontMetrics lf = g.getFontMetrics();
                g.drawString(lines[i], (W - lf.stringWidth(lines[i])) / 2, H / 2 - 50 + i * 32);
            }

            g.setColor(Color.GRAY);
            g.setFont(new Font("Arial", Font.BOLD, 18));
            String exit = "Нажмите ENTER, чтобы закрыть игру";
            g.drawString(exit, (W - g.getFontMetrics().stringWidth(exit)) / 2, H - 90);
        } else {
            // --- ИГРОВОЙ HUD ---
            if (player.isHiding) {
                // Эффект шкафчика: тёмные полосы-жалюзи
                g.setColor(new Color(5, 6, 8, 160));
                g.fillRect(0, 0, W, H);
                g.setColor(new Color(0, 0, 0, 235));
                for (int y = 0; y < H; y += 26) {
                    g.fillRect(0, y, W, 15);
                }
                g.setColor(new Color(120, 200, 255));
                g.setFont(new Font("Arial", Font.BOLD, 18));
                g.drawString("ВЫ В ШКАФЧИКЕ // [E] Выйти // Мышь — осмотреться", W / 2 - 240, H - 70);
            }

            // Прицел
            if (!player.isHiding) {
                g.setColor(new Color(255, 240, 190, 160));
                g.drawLine(W / 2 - 6, H / 2, W / 2 + 6, H / 2);
                g.drawLine(W / 2, H / 2 - 6, W / 2, H / 2 + 6);
            }

            // Верхняя панель
            g.setColor(new Color(0, 0, 0, 175));
            g.fillRect(0, 0, W, 42);
            g.setColor(new Color(220, 40, 40));
            g.setFont(new Font("Monospaced", Font.BOLD, 16));
            g.drawString("NEUROTECH // ОФИС 2027 [REC]", 20, 27);

            g.setColor(new Color(180, 255, 200));
            g.setFont(new Font("Arial", Font.PLAIN, 15));
            g.drawString("Документы: Резюме[" + (player.hasItem("resume") ? "V" : "X") + "]  " +
                    "SQL[" + (player.hasItem("sql") ? "V" : "X") + "]  " +
                    "ИИ[" + (player.hasItem("ai") ? "V" : "X") + "]", 330, 27);

            // Статус дрона
            Entity drone = getActiveDrone();
            if (drone != null) {
                if (drone.droneState == Entity.DroneState.CHASE) {
                    g.setColor(new Color(255, 30, 30, (int)(180 + 70 * Math.abs(Math.sin(time * 10)))));
                    g.setFont(new Font("Arial", Font.BOLD, 18));
                    g.drawString("!!! ATS-СМОТРИТЕЛЬ ПРЕСЛЕДУЕТ ВАС !!!", W / 2 - 200, 70);
                } else if (drone.droneState == Entity.DroneState.SEARCH) {
                    g.setColor(new Color(255, 170, 30));
                    g.setFont(new Font("Arial", Font.BOLD, 16));
                    g.drawString("ATS-Смотритель ищет вас...", W / 2 - 120, 70);
                } else if (tensionSmoothed > 0.15f) {
                    g.setColor(new Color(200, 150, 40));
                    g.setFont(new Font("Arial", Font.BOLD, 15));
                    g.drawString("Он где-то рядом...", W / 2 - 80, 70);
                }
            }

            // Виньетка
            for (int i = 0; i < 60; i++) {
                g.setColor(new Color(0, 0, 0, i * 3));
                g.drawRect(i, i, W - i * 2, H - i * 2);
            }

            // Нижняя подсказка
            g.setColor(new Color(0, 0, 0, 160));
            g.fillRect(0, H - 36, W, 36);
            g.setColor(Color.LIGHT_GRAY);
            g.setFont(new Font("Arial", Font.PLAIN, 14));
            g.drawString("WASD — ходьба | Мышь — обзор | E — взаимодействие/шкафчик | ESC — выход", 20, H - 12);

            if (messageTimer > 0) {
                g.setColor(new Color(0, 0, 0, 215));
                g.fillRect(W / 2 - 320, H - 105, 640, 46);
                g.setColor(Color.YELLOW);
                g.setFont(new Font("Arial", Font.BOLD, 16));
                FontMetrics fm = g.getFontMetrics();
                g.drawString(message, W / 2 - fm.stringWidth(message) / 2, H - 75);
            }
        }

        hud.render();
    }
}