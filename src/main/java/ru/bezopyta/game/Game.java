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
    private boolean enterPressedLast = false;
    private String message = "";
    private float messageTimer = 0f;

    private float jumpscareTimer = 0f;
    private String endingTitle = "";
    private String endingText = "";
    private float tensionSmoothed = 0f;
    private float cameraShake = 0f;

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
                showMessage("03:14 AM // Соберите 3 документа и найдите кабинет CEO");
            }
            render();
            return;
        }

        if (state == State.JUMPSCARE) {
            jumpscareTimer -= dt;
            cameraShake = 0.12f;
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

        // Мышь (работает всегда в PLAYING)
        float dx = window.consumeMouseDeltaX();
        float dy = window.consumeMouseDeltaY();
        float sens = 0.0022f;
        player.yaw += dx * sens;
        player.pitch += dy * sens;
        player.pitch = Math.max(-1.15f, Math.min(1.15f, player.pitch));

        // Движение
        float moveSpeed = 2.85f;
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

        updateDrone(dt);

        // Взаимодействие (E)
        boolean eDown = window.isKeyDown(GLFW_KEY_E);
        if (eDown && !ePressedLast) {
            interact();
        }
        ePressedLast = eDown;

        render();
    }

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
        boolean detected = dist < 8.5f;

        if (detected) {
            drone.alertLevel = Math.min(1f, drone.alertLevel + dt * 2.5f);
            // Дрон преследует игрока
            float dx = player.position.x - drone.x;
            float dz = player.position.z - drone.z;
            float l = (float) Math.hypot(dx, dz);
            if (l > 0.01f) {
                float chaseSpeed = 2.35f;
                float mx = (dx / l) * chaseSpeed * dt;
                float mz = (dz / l) * chaseSpeed * dt;
                moveEntityWithWalls(drone, mx, 0);
                moveEntityWithWalls(drone, 0, mz);
            }
        } else {
            drone.alertLevel = Math.max(0f, drone.alertLevel - dt * 0.8f);
            // Патрулирование по точкам маршрута
            float[] wp = level.patrolPath[drone.patrolIndex % level.patrolPath.length];
            float dx = wp[0] - drone.x;
            float dz = wp[1] - drone.z;
            float l = (float) Math.hypot(dx, dz);
            if (l < 0.25f) {
                drone.patrolIndex = (drone.patrolIndex + 1) % level.patrolPath.length;
            } else {
                float patrolSpeed = 1.45f;
                moveEntityWithWalls(drone, (dx / l) * patrolSpeed * dt, 0);
                moveEntityWithWalls(drone, 0, (dz / l) * patrolSpeed * dt);
            }
        }

        // Плавное левитирование
        drone.y = 1.15f + (float) Math.sin(time * 3.2f) * 0.08f;

        // Звук напряжения и сердцебиения
        tensionSmoothed += (drone.alertLevel - tensionSmoothed) * Math.min(1f, dt * 4f);
        sound.setTension(tensionSmoothed);

        // Столкновение с игроком -> Скример -> Концовка (без вылетов!)
        if (dist < 0.72f) {
            drone.active = false;
            state = State.JUMPSCARE;
            jumpscareTimer = 1.6f;
            endingTitle = "КОНЦОВКА: ОТКЛОНЁН";
            endingText = "ATS-Смотритель засёк вас в коридоре.\nВаше резюме признано нерелевантным.\nАккаунт на HH.ru заблокирован навсегда.\n\nСовет: обходите коридор по дальним комнатам.";
            sound.triggerScare();
        }
    }

    private void moveEntityWithWalls(Entity e, float dx, float dz) {
        float nx = e.x + dx;
        float nz = e.z + dz;
        float r = 0.32f;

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
        float r = 0.28f;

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

        if (nearest.type == Entity.Type.ITEM) {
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

        // Пол и потолок
        renderer.drawBox(10.5f, -0.05f, 8.5f, 21f, 0.1f, 17f, 0, level.texFloor, 1, 1, 1, false);
        renderer.drawBox(10.5f, 2.65f, 8.5f, 21f, 0.1f, 17f, 0, level.texCeiling, 1, 1, 1, false);

        // Стены (часть с жуткой текстурой)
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
                    // Многосоставной ATS-Дрон («Смотритель»)
                    float hover = e.y;
                    float scanPulse = 0.7f + 0.3f * (float) Math.sin(time * 12f);
                    // Тёмный корпус
                    renderer.drawBox(e.x, hover, e.z, 0.55f, 0.55f, 0.55f, time * 35f, level.texMetal, 0.35f, 0.35f, 0.4f, false);
                    // Верхняя антенна
                    renderer.drawBox(e.x, hover + 0.42f, e.z, 0.08f, 0.35f, 0.08f, 0, level.texMetal, 0.2f, 0.2f, 0.25f, false);
                    // Боковые «клешни»/датчики
                    renderer.drawBox(e.x - 0.36f, hover - 0.1f, e.z, 0.14f, 0.32f, 0.14f, time * 90f, level.texMetal, 0.25f, 0.25f, 0.3f, false);
                    renderer.drawBox(e.x + 0.36f, hover - 0.1f, e.z, 0.14f, 0.32f, 0.14f, -time * 90f, level.texMetal, 0.25f, 0.25f, 0.3f, false);
                    // Пульсирующий красный глаз (ярче при тревоге)
                    float eyeGlow = (0.6f + e.alertLevel * 0.4f) * scanPulse;
                    renderer.drawBox(e.x, hover + 0.05f, e.z, 0.34f, 0.16f, 0.34f, 0, level.texWhite, 1.0f * eyeGlow, 0.05f, 0.03f, true);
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

            // CRT-полосы
            g.setColor(new Color(180, 20, 20, 45));
            g.setFont(new Font("Monospaced", Font.BOLD, 38));
            g.drawString("NEUROTECH CORP // PROTOCOL 2027", 140, 130);

            g.setColor(new Color(220, 220, 220));
            g.setFont(new Font("Arial", Font.BOLD, 24));
            g.drawString("ВРЕМЯ: 03:14 AM. ОФИС ПУСТ.", 140, 210);

            g.setFont(new Font("Arial", Font.PLAIN, 19));
            String[] introLines = {
                    "Вы — выпускник техникума по специальности «Информационные системы и программирование».",
                    "Вам пришло письмо: «Вы приняты на стажировку в NeuroTech. Явитесь ночью».",
                    "Внутри никого нет. Свет мигает. По громкой связи звучит голос NeuroHR 3000:",
                    "",
                    "«Добро пожаловать. Для прохождения стажировки соберите 3 документа:",
                    "  1) SQL-токен (Серверная — слева-сверху)",
                    "  2) Резюме v47 (Архив — справа-сверху)",
                    "  3) Бейдж ИИ-совместимости (Кабинет менеджера — справа-снизу)",
                    "",
                    "Затем откройте дверь в кабинет CEO и встретьтесь с Егором.",
                    "ВНИМАНИЕ: По коридорам патрулирует ATS-Смотритель. Не подпускайте его близко!»"
            };
            g.setColor(new Color(190, 190, 190));
            for (int i = 0; i < introLines.length; i++) {
                g.drawString(introLines[i], 140, 270 + i * 30);
            }

            g.setColor(Color.YELLOW);
            g.setFont(new Font("Arial", Font.BOLD, 22));
            g.drawString(">> НАЖМИТЕ ENTER, ЧТОБЫ НАЧАТЬ СТАЖИРОВКУ <<", 140, H - 110);
        } else if (state == State.JUMPSCARE) {
            // Красный экран скримера
            int flicker = rnd.nextInt(120);
            g.setColor(new Color(120 + flicker, 0, 0, 210));
            g.fillRect(0, 0, W, H);

            // Огромный глаз дрона в центре
            g.setColor(Color.BLACK);
            g.fillOval(W / 2 - 180, H / 2 - 140, 360, 280);
            g.setColor(new Color(255, 20, 20));
            g.fillOval(W / 2 - 90, H / 2 - 60, 180, 120);
            g.setColor(Color.WHITE);
            g.fillOval(W / 2 - 25, H / 2 - 25, 50, 50);

            g.setColor(Color.WHITE);
            g.setFont(new Font("Monospaced", Font.BOLD, 46));
            g.drawString("ATS_DRONE: REJECTED", W / 2 - 280, 110);

            // Глитч-полосы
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
            g.setFont(new Font("Arial", Font.PLAIN, 21));
            String[] lines = endingText.split("\n");
            for (int i = 0; i < lines.length; i++) {
                FontMetrics lf = g.getFontMetrics();
                g.drawString(lines[i], (W - lf.stringWidth(lines[i])) / 2, H / 2 - 50 + i * 34);
            }

            g.setColor(Color.GRAY);
            g.setFont(new Font("Arial", Font.BOLD, 18));
            String exit = "Нажмите ENTER, чтобы закрыть игру";
            g.drawString(exit, (W - g.getFontMetrics().stringWidth(exit)) / 2, H - 90);
        } else {
            // --- ИГРОВОЙ HUD ---
            // Прицел-фонарик
            g.setColor(new Color(255, 240, 190, 160));
            g.drawLine(W / 2 - 6, H / 2, W / 2 + 6, H / 2);
            g.drawLine(W / 2, H / 2 - 6, W / 2, H / 2 + 6);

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

            // Индикатор опасности дрона
            if (tensionSmoothed > 0.25f) {
                g.setColor(new Color(255, 30, 30, (int)(180 + 70 * Math.abs(Math.sin(time * 10)))));
                g.setFont(new Font("Arial", Font.BOLD, 18));
                g.drawString("ОБНАРУЖЕН ATS-ДРОН! БЕГИТЕ ИЛИ ПРЯЧЬТЕСЬ", W / 2 - 220, 70);
            }

            // Виньетка по краям (усиливает клаустрофобию)
            for (int i = 0; i < 60; i++) {
                g.setColor(new Color(0, 0, 0, i * 3));
                g.drawRect(i, i, W - i * 2, H - i * 2);
            }

            // Нижняя подсказка
            g.setColor(new Color(0, 0, 0, 160));
            g.fillRect(0, H - 36, W, 36);
            g.setColor(Color.LIGHT_GRAY);
            g.setFont(new Font("Arial", Font.PLAIN, 14));
            g.drawString("WASD — ходьба | Мышь — обзор | E — взаимодействие | ESC — выход", 20, H - 12);

            if (messageTimer > 0) {
                g.setColor(new Color(0, 0, 0, 215));
                g.fillRect(W / 2 - 300, H - 105, 600, 46);
                g.setColor(Color.YELLOW);
                g.setFont(new Font("Arial", Font.BOLD, 16));
                FontMetrics fm = g.getFontMetrics();
                g.drawString(message, W / 2 - fm.stringWidth(message) / 2, H - 75);
            }
        }

        hud.render();
    }
}