package ru.bezopyta.game;

import org.joml.Vector3f;
import java.util.HashSet;
import java.util.Set;

public class Player {
    public final Vector3f position = new Vector3f(4.5f, 1.65f, 19.5f);
    public float yaw = -1.57f;
    public float pitch = 0f;
    public float bobTimer = 0f;
    public float stepDistance = 0f;

    // Бег и присед
    public boolean isCrouching = false;
    public boolean isSprinting = false;
    public float currentEyeHeight = 1.65f;

    // Прятки с анимацией (0 = снаружи, 1 = внутри шкафчика)
    public boolean isHiding = false;
    public String hidingSpotId = null;
    public float lockerAnim = 0f;
    public float lockerTarget = 0f;
    public boolean lockerTransitioning = false;

    public final Set<String> inventory = new HashSet<>();

    public boolean hasItem(String id) {
        return inventory.contains(id);
    }
}