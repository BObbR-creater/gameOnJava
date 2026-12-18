package ru.bezopyta.game;

public class Entity {
    public enum Type {
        ITEM, DOOR, NPC_TERMINAL, ENEMY, LAMP, PROP, HIDING_SPOT
    }

    public enum DroneState {
        PATROL, CHASE, SEARCH
    }

    public final String id;
    public final String name;
    public final Type type;
    public float x, y, z;
    public float scaleX, scaleY, scaleZ;
    public float rotY = 0f;
    public boolean active = true;
    public boolean locked = false;
    public boolean open = false;

    // Состояние ИИ дрона
    public DroneState droneState = DroneState.PATROL;
    public float droneYaw = 0f;
    public float lastSeenX = 0f, lastSeenZ = 0f;
    public float lostSightTimer = 0f;
    public float searchTimer = 0f;
    public float alertLevel = 0f;
    public int patrolIndex = 0;
    public boolean sawPlayerHide = false;

    public Entity(String id, String name, Type type, float x, float y, float z,
                  float sx, float sy, float sz) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.x = x; this.y = y; this.z = z;
        this.scaleX = sx; this.scaleY = sy; this.scaleZ = sz;
    }

    public float distanceTo(float px, float pz) {
        float dx = x - px;
        float dz = z - pz;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }
}