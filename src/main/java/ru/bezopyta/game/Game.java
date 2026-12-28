package ru.bezopyta.game;

import org.joml.Vector3f;
import ru.bezopyta.engine.HudOverlay;
import ru.bezopyta.engine.Renderer;
import ru.bezopyta.engine.SoundEngine;
import ru.bezopyta.engine.Window;

import java.awt.*;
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
    private boolean cPressedLast = false;
    private boolean enterPressedLast = false;
    private String message = "";
    private float messageTimer = 0f;

    private float jumpscareTimer = 0f;
    private String jumpscareReason = "";
    private String endingTitle = "";
    private String endingText = "";
    private float tensionSmoothed = 0f;
    private float cameraShake = 0f;

    private float droneStuckTimer = 0f;
    private float droneLastX = 0f, droneLastZ = 0f;

    // Переиспользуемые векторы, чтобы не создавать мусор каждый кадр
    private final Vector3f camDirVec = new Vector3f();
    private final Vector3f dronePosVec = new Vector3f();
    private final Vector3f[] lampPosVecs = {
            new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()
    };

    public Game(Window window) {
        this.window = window;
        this.renderer = new Renderer(window.getWidth(), window.getHeight());
        this.hud = new HudOverlay(window.getWidth(), window.getHeight());
        this.sound = new SoundEngine();
        this.level = new Level();
        this.player = new Player();

        Entity d = getActiveDrone();
        if (d != null) {
            droneLastX = d.x;
            droneLastZ = d.z;
        }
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
                showMessage("03:14 AM // Соберите 3 документа. Shift — бег, C — присед, E — шкафчик/действие");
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

        if (messageTimer > 0) messageTimer -= dt;
        cameraShake *= 0.88f;

        float dx = window.consumeMouseDeltaX();
        float dy = window.consumeMouseDeltaY();
        float sens = 0.0022f;
        player.yaw += dx * sens;
        player.pitch += dy * sens;
        if (player.lockerAnim > 0.5f) {
            player.pitch = Math.max(-0.7f, Math.min(0.7f, player.pitch));
        } else {
            player.pitch = Math.max(-1.15f, Math.min(1.15f, player.pitch));
        }

        boolean cDown = window.isKeyDown(GLFW_KEY_C);
        if (cDown && !cPressedLast && !player.lockerTransitioning && !player.isHiding) {
            player.isCrouching = !player.isCrouching;
            showMessage(player.isCrouching
                    ? "Вы присели (тише шаги, дрон видит хуже)"
                    : "Вы выпрямились");
        }
        cPressedLast = cDown;

        boolean shiftDown = window.isKeyDown(GLFW_KEY_LEFT_SHIFT) || window.isKeyDown(GLFW_KEY_RIGHT_SHIFT);
        player.isSprinting = shiftDown && !player.isCrouching && !player.isHiding && !player.lockerTransitioning;

        float targetEye = player.isCrouching ? 1.02f : 1.65f;
        if (player.lockerAnim > 0.01f) {
            targetEye = (player.isCrouching ? 0.95f : 1.45f);
        }
        player.currentEyeHeight += (targetEye - player.currentEyeHeight) * Math.min(1f, dt * 10f);
        player.position.y = player.currentEyeHeight;

        if (player.lockerTransitioning) {
            float speed = 3.0f;
            if (player.lockerAnim < player.lockerTarget) {
                player.lockerAnim = Math.min(player.lockerTarget, player.lockerAnim + dt * speed);
            } else if (player.lockerAnim > player.lockerTarget) {
                player.lockerAnim = Math.max(player.lockerTarget, player.lockerAnim - dt * speed);
            }
            if (Math.abs(player.lockerAnim - player.lockerTarget) < 0.001f) {
                player.lockerTransitioning = false;
                if (player.lockerTarget >= 1f) {
                    player.isHiding = true;
                    showMessage("Вы в шкафчике. Мышь — осмотреться, [E] — выйти");
                } else {
                    player.isHiding = false;
                    player.hidingSpotId = null;
                    showMessage("Вы вышли из шкафчика.");
                }
            }
        }

        if (!player.isHiding && !player.lockerTransitioning) {
            float moveSpeed = 2.85f;
            if (player.isCrouching) moveSpeed = 1.55f;
            else if (player.isSprinting) moveSpeed = 4.65f;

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
                float bobRate = player.isSprinting ? 13.0f : (player.isCrouching ? 5.0f : 8.5f);
                player.bobTimer += dt * bobRate;

                float stepThreshold = player.isSprinting ? 1.25f : (player.isCrouching ? 2.0f : 1.65f);
                if (player.stepDistance > stepThreshold) {
                    player.stepDistance = 0f;
                    sound.triggerStep(player.isCrouching, player.isSprinting);
                }
            } else {
                player.bobTimer = 0;
            }
        } else {
            player.bobTimer = 0;
        }

        updateDrone(dt);

        boolean eDown = window.isKeyDown(GLFW_KEY_E);
        if (eDown && !ePressedLast) {
            interact();
        }
        ePressedLast = eDown;

        render();
    }

    private void updateDrone(float dt) {
        Entity drone = getActiveDrone();
        if (drone == null) return;

        float dist = drone.distanceTo(player.position.x, player.position.z);
        float prox = Math.max(0f, 1f - (dist / 16.0f));
        sound.setDroneProximity(prox);

        float moved = (float) Math.hypot(drone.x - droneLastX, drone.z - droneLastZ);
        droneLastX = drone.x;
        droneLastZ = drone.z;
        if (moved < 0.0002f) droneStuckTimer += dt;
        else droneStuckTimer = 0f;

        if (drone.sawPlayerHide) {
            if (dist > 0.6f) {
                steerDirect(drone, player.position.x, player.position.z, 3.0f, dt);
            } else {
                triggerJumpscare("ДРОН УВИДЕЛ, КАК ВЫ ПРЯТАЛИСЬ!",
                        "Вы попытались спрятаться на глазах у ATS-Смотрителя.\nОн открыл шкафчик и вынес вердикт: ОТКЛОНЕНО.");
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
            float maxLost = player.isCrouching ? 2.6f : 4.2f;
            if (drone.lostSightTimer > maxLost) {
                drone.droneState = Entity.DroneState.SEARCH;
                drone.searchTimer = 3.0f;
            }
        }

        switch (drone.droneState) {
            case PATROL -> {
                drone.alertLevel = Math.max(0f, drone.alertLevel - dt * 0.8f);
                float[] wp = level.patrolPath[drone.patrolIndex % level.patrolPath.length];
                float wDist = (float) Math.hypot(wp[0] - drone.x, wp[1] - drone.z);

                if (wDist < 0.45f || droneStuckTimer > 0.25f) {
                    drone.patrolIndex = (drone.patrolIndex + 1) % level.patrolPath.length;
                    droneStuckTimer = 0f;
                    wp = level.patrolPath[drone.patrolIndex % level.patrolPath.length];
                }
                steerDirect(drone, wp[0], wp[1], 1.85f, dt);
            }
            case CHASE -> {
                drone.alertLevel = Math.min(1f, drone.alertLevel + dt * 2.5f);
                steerDirect(drone, drone.lastSeenX, drone.lastSeenZ, 2.45f, dt);
            }
            case SEARCH -> {
                drone.alertLevel = Math.max(0.3f, drone.alertLevel - dt * 0.35f);
                drone.searchTimer -= dt;
                if (drone.searchTimer <= 0f) {
                    drone.droneState = Entity.DroneState.PATROL;
                } else {
                    float sDist = (float) Math.hypot(drone.lastSeenX - drone.x, drone.lastSeenZ - drone.z);
                    if (sDist > 0.7f) {
                        steerDirect(drone, drone.lastSeenX, drone.lastSeenZ, 1.9f, dt);
                    } else {
                        drone.droneYaw += dt * 2.2f;
                    }
                }
            }
        }

        drone.y = 1.15f + (float) Math.sin(time * 3.2f) * 0.08f;
        tensionSmoothed += (drone.alertLevel - tensionSmoothed) * Math.min(1f, dt * 4f);
        sound.setTension(tensionSmoothed);

        if (!player.isHiding && dist < 0.75f && drone.droneState == Entity.DroneState.CHASE) {
            triggerJumpscare("ATS-СМОТРИТЕЛЬ НАСТИГ ВАС!",
                    "ATS-Смотритель засёк вас в коридоре.\nВаше резюме признано нерелевантным.\nАккаунт на HH.ru заблокирован навсегда.");
        }
    }

    private boolean canDroneSeePlayer(Entity drone) {
        if (player.isHiding) return false;
        return canDroneSeePosition(drone, player.position.x, player.position.z);
    }

    private boolean canDroneSeePlayerUnhidden(Entity drone) {
        return canDroneSeePosition(drone, player.position.x, player.position.z);
    }

    private boolean canDroneSeePosition(Entity drone, float px, float pz) {
        float dx = px - drone.x;
        float dz = pz - drone.z;
        float dist = (float) Math.hypot(dx, dz);

        float maxRange = 12.0f;
        if (player.isCrouching) maxRange = 7.5f;
        else if (player.isSprinting) maxRange = 14.0f;

        if (dist > maxRange) return false;
        if (!level.hasLineOfSight(drone.x, drone.z, px, pz)) return false;

        if (dist < (player.isCrouching ? 1.5f : 2.3f)) return true;

        float fx = (float) Math.cos(drone.droneYaw);
        float fz = (float) Math.sin(drone.droneYaw);
        float dot = (dx * fx + dz * fz) / dist;
        float coneDot = player.isCrouching ? 0.64f : 0.55f;
        return dot > coneDot;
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
        float r = 0.20f;

        if (!level.isWall((int) (nx + r), (int) e.z) &&
                !level.isWall((int) (nx - r), (int) e.z) &&
                !level.isWall((int) nx, (int) (e.z + r)) &&
                !level.isWall((int) nx, (int) (e.z - r)) &&
                !level.isBlockedForDrone(nx, e.z)) {
            e.x = nx;
        }

        if (!level.isWall((int) e.x, (int) (nz + r)) &&
                !level.isWall((int) e.x, (int) (nz - r)) &&
                !level.isWall((int) (e.x + r), (int) nz) &&
                !level.isWall((int) (e.x - r), (int) nz) &&
                !level.isBlockedForDrone(e.x, nz)) {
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

    private float findBestLookAngle(float lx, float lz) {
        float[] angles = {0f, (float)(Math.PI/2), (float)Math.PI, (float)(-Math.PI/2)};
        float bestAngle = 0f;
        float bestScore = -1f;
        for (float ang : angles) {
            float score = 0f;
            for (float d = 0.5f; d <= 3.0f; d += 0.5f) {
                int cx = (int) (lx + Math.cos(ang) * d);
                int cz = (int) (lz + Math.sin(ang) * d);
                if (level.isWall(cx, cz)) break;
                score += 1f;
            }
            if (score > bestScore) {
                bestScore = score;
                bestAngle = ang;
            }
        }
        return bestAngle;
    }

    private void interact() {
        if (player.lockerTransitioning) return;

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
            sound.triggerLocker();
            player.isHiding = false;
            player.lockerTarget = 0f;
            player.lockerTransitioning = true;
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
            if (drone != null && (canDroneSeePlayerUnhidden(drone)
                    || (drone.droneState == Entity.DroneState.CHASE
                    && drone.distanceTo(player.position.x, player.position.z) < 8.5f
                    && level.hasLineOfSight(drone.x, drone.z, player.position.x, player.position.z)))) {
                drone.sawPlayerHide = true;
                triggerJumpscare("ОН УВИДЕЛ, КАК ВЫ ПРЯЧЕТЕСЬ!",
                        "ATS-Смотритель заметил, как вы нырнули в шкафчик.\nСкрытность не сработала.");
                return;
            }
            sound.triggerLocker();
            player.isCrouching = false;
            player.position.x = nearest.x;
            player.position.z = nearest.z;
            player.yaw = findBestLookAngle(nearest.x, nearest.z);
            player.pitch = 0f;
            player.hidingSpotId = nearest.id;
            player.lockerTarget = 1f;
            player.lockerTransitioning = true;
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
        jumpscareTimer = 1.8f;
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

        camDirVec.set(
                (float) (Math.cos(player.pitch) * Math.cos(player.yaw)),
                (float) Math.sin(player.pitch),
                (float) (Math.cos(player.pitch) * Math.sin(player.yaw))
        );

        float bobAmp = player.isSprinting ? 0.075f : (player.isCrouching ? 0.025f : 0.045f);
        float bobY = (float) Math.sin(player.bobTimer) * bobAmp;

        dronePosVec.set(0, -100, 0);
        float droneAlert = 0f;
        for (Entity e : level.entities) {
            if (e.type == Entity.Type.ENEMY && e.active) {
                dronePosVec.set(e.x, e.y + 0.25f, e.z);
                droneAlert = e.alertLevel;
            }
        }

        int li = 0;
        for (Entity e : level.entities) {
            if (e.type == Entity.Type.LAMP && li < 4) {
                lampPosVecs[li++].set(e.x, e.y, e.z);
            }
        }
        for (int i = li; i < 4; i++) lampPosVecs[i].set(0, -100, 0);

        renderer.beginFrame(player.position, camDirVec, bobY + cameraShake, time, dronePosVec, droneAlert, lampPosVecs);

        // Пол и потолок
        renderer.drawBox(17.5f, -0.05f, 11.5f, 35f, 0.1f, 23f, 0, level.texFloor, 1, 1, 1, false);
        renderer.drawBox(17.5f, 2.65f, 11.5f, 35f, 0.1f, 23f, 0, level.texCeiling, 1, 1, 1, false);

        // Нормализованный горизонтальный forward камеры для отсечения
        float fLen = (float) Math.hypot(camDirVec.x, camDirVec.z);
        float fwdX = fLen > 0.0001f ? camDirVec.x / fLen : 1f;
        float fwdZ = fLen > 0.0001f ? camDirVec.z / fLen : 0f;
        float camX = player.position.x;
        float camZ = player.position.z;

        // Стены с отсечением по дистанции и задней полусфере (дальше 18м всё уже скрыто туманом)
        for (float[] wt : level.wallTiles) {
            float wx = wt[0], wz = wt[1];
            float dx = wx - camX, dz = wz - camZ;
            float distSq = dx * dx + dz * dz;
            if (distSq > 22f * 22f) continue;
            if (distSq > 6f * 6f) {
                float dist = (float) Math.sqrt(distSq);
                if ((dx * fwdX + dz * fwdZ) / dist < -0.35f) continue;
            }
            int tex = (((int) wx + (int) wz) % 5 == 0) ? level.texWallCreepy : level.texWall;
            renderer.drawBox(wx, 1.3f, wz, 1f, 2.6f, 1f, 0, tex, 1, 1, 1, false);
        }

        // Сущности с отсечением
        for (Entity e : level.entities) {
            if (!e.active && e.type != Entity.Type.LAMP) continue;

            if (e.type != Entity.Type.LAMP) {
                float dx = e.x - camX, dz = e.z - camZ;
                float distSq = dx * dx + dz * dz;
                if (distSq > 24f * 24f) continue;
                if (distSq > 8f * 8f) {
                    float dist = (float) Math.sqrt(distSq);
                    if ((dx * fwdX + dz * fwdZ) / dist < -0.4f) continue;
                }
            }

            switch (e.type) {
                case LAMP -> renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, 0, level.texWhite, 1.0f, 0.9f, 0.65f, true);

                case ITEM -> renderer.drawBox(e.x, e.y + (float) Math.sin(time * 3.2f + e.x) * 0.1f, e.z,
                        e.scaleX, e.scaleY, e.scaleZ, time * 80f, level.texWhite, 0.15f, 0.95f, 1.0f, true);

                case DOOR -> {
                    int tex = e.locked ? level.texDoorLocked : level.texDoor;
                    renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, 0, tex, 1, 1, 1, false);
                }

                case HIDING_SPOT -> {
                    boolean isCurrentLocker = player.hidingSpotId != null
                            && e.id.equals(player.hidingSpotId)
                            && player.lockerAnim > 0.15f;
                    if (!isCurrentLocker) {
                        renderer.drawBox(e.x, e.y, e.z, e.scaleX, e.scaleY, e.scaleZ, 0, level.texLocker, 1, 1, 1, false);
                    }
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
                    "УПРАВЛЕНИЕ: WASD — ходьба | Shift — бег | C — присед | Мышь — обзор",
                    "E — подобрать / открыть / спрятаться в шкафчик.",
                    "ВНИМАНИЕ: По коридорам ходит ATS-Смотритель. Если он вас заметил — прячьтесь в шкафчик,",
                    "КОГДА ОН НЕ СМОТРИТ. Если увидит, как вы залезаете — убьёт!»"
            };
            g.setColor(new Color(190, 190, 190));
            for (int i = 0; i < introLines.length; i++) {
                g.drawString(introLines[i], 140, 245 + i * 27);
            }

            g.setColor(Color.YELLOW);
            g.setFont(new Font("Arial", Font.BOLD, 22));
            g.drawString(">> НАЖМИТЕ ENTER, ЧТОБЫ НАЧАТЬ СТАЖИРОВКУ <<", 140, H - 65);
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
            g.setFont(new Font("Monospaced", Font.BOLD, 36));
            g.drawString("ATS_DRONE: " + jumpscareReason, 80, 100);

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
            if (player.lockerAnim > 0.01f) {
                float a = player.lockerAnim;
                int sideW = (int) ((W * 0.11f) * a);
                int topH = (int) ((H * 0.07f) * a);
                int botH = (int) ((H * 0.08f) * a);

                g.setColor(new Color(20, 24, 30, 240));
                g.fillRect(0, 0, sideW, H);
                g.fillRect(W - sideW, 0, sideW, H);
                g.fillRect(0, 0, W, topH);
                g.fillRect(0, H - botH, W, botH);

                if (a > 0.25f) {
                    float slatAlpha = Math.min(1f, (a - 0.25f) / 0.75f);
                    int slatStep = 64;
                    for (int y = topH + 20; y < H - botH - 20; y += slatStep) {
                        g.setColor(new Color(14, 18, 24, (int) (175 * slatAlpha)));
                        g.fillRect(sideW, y, W - sideW * 2, 12);
                        g.setColor(new Color(90, 105, 125, (int) (150 * slatAlpha)));
                        g.fillRect(sideW, y + 11, W - sideW * 2, 2);
                    }
                }

                g.setColor(new Color(95, 110, 130, (int) (220 * a)));
                g.fillRect(sideW - 3, 0, 3, H);
                g.fillRect(W - sideW, 0, 3, H);
                g.fillRect(0, topH - 3, W, 3);
                g.fillRect(0, H - botH, W, 3);

                if (a > 0.7f) {
                    g.setColor(new Color(120, 210, 255));
                    g.setFont(new Font("Arial", Font.BOLD, 16));
                    String lockerHint = "[E] Выйти из шкафчика  |  Мышь — смотреть через прорези";
                    g.drawString(lockerHint, (W - g.getFontMetrics().stringWidth(lockerHint)) / 2, H - 18);
                }
            }

            if (!player.isHiding && player.lockerAnim < 0.1f) {
                g.setColor(new Color(255, 240, 190, 160));
                g.drawLine(W / 2 - 6, H / 2, W / 2 + 6, H / 2);
                g.drawLine(W / 2, H / 2 - 6, W / 2, H / 2 + 6);
            }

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

            String stance = player.isHiding ? "В ШКАФУ" :
                    (player.isCrouching ? "ПРИСЕД (ТИХО)" : (player.isSprinting ? "БЕГ (ШУМНО)" : "ШАГ"));
            g.setColor(player.isSprinting ? new Color(255, 180, 50) :
                    (player.isCrouching ? new Color(120, 220, 255) : Color.LIGHT_GRAY));
            g.setFont(new Font("Arial", Font.BOLD, 14));
            g.drawString("[" + stance + "]", W - 160, 27);

            Entity drone = getActiveDrone();
            if (drone != null) {
                if (drone.droneState == Entity.DroneState.CHASE) {
                    g.setColor(new Color(255, 30, 30, (int) (180 + 70 * Math.abs(Math.sin(time * 10)))));
                    g.setFont(new Font("Arial", Font.BOLD, 18));
                    g.drawString("!!! ATS-СМОТРИТЕЛЬ ПРЕСЛЕДУЕТ ВАС !!!", W / 2 - 200, 70);
                } else if (drone.droneState == Entity.DroneState.SEARCH) {
                    g.setColor(new Color(255, 170, 30));
                    g.setFont(new Font("Arial", Font.BOLD, 16));
                    g.drawString("ATS-Смотритель ищет вас...", W / 2 - 120, 70);
                } else if (tensionSmoothed > 0.15f) {
                    g.setColor(new Color(200, 150, 40));
                    g.setFont(new Font("Arial", Font.BOLD, 15));
                    g.drawString("Слышна жуткая мелодия... Он где-то рядом", W / 2 - 165, 70);
                }
            }

            if (player.lockerAnim < 0.5f) {
                for (int i = 0; i < 45; i++) {
                    g.setColor(new Color(0, 0, 0, i * 3));
                    g.drawRect(i, i, W - i * 2, H - i * 2);
                }
            }

            if (player.lockerAnim < 0.1f) {
                g.setColor(new Color(0, 0, 0, 160));
                g.fillRect(0, H - 36, W, 36);
                g.setColor(Color.LIGHT_GRAY);
                g.setFont(new Font("Arial", Font.PLAIN, 14));
                g.drawString("WASD — ходьба | Shift — бег | C — присед | Мышь — обзор | E — действие/шкафчик | ESC — выход", 20, H - 12);
            }

            if (messageTimer > 0 && player.lockerAnim < 0.6f) {
                g.setColor(new Color(0, 0, 0, 215));
                g.fillRect(W / 2 - 340, H - 105, 680, 46);
                g.setColor(Color.YELLOW);
                g.setFont(new Font("Arial", Font.BOLD, 16));
                FontMetrics fm = g.getFontMetrics();
                g.drawString(message, W / 2 - fm.stringWidth(message) / 2, H - 75);
            }
        }

        hud.render();
    }
}