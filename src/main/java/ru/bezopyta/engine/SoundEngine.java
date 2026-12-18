package ru.bezopyta.engine;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.Random;

public class SoundEngine {
    private static final float SAMPLE_RATE = 22050f;
    private final SourceDataLine line;
    private volatile boolean running = true;
    private final Thread thread;
    private final Random rnd = new Random();

    // Состояние звука
    private volatile float tension = 0f;      // 0..1 близость дрона
    private volatile float stepEnv = 0f;      // огибающая шага
    private volatile float pickupEnv = 0f;    // звук подбора
    private volatile float doorEnv = 0f;      // звук двери
    private volatile float scareEnv = 0f;     // скример
    private volatile boolean alertBeep = false;

    private double phaseHum = 0, phaseHum2 = 0, phaseScare = 0, phasePickup = 0;
    private double lastStepTrigger = 0;

    public SoundEngine() {
        SourceDataLine tempLine = null;
        try {
            AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
            tempLine = AudioSystem.getSourceDataLine(format);
            tempLine.open(format, 4096);
            tempLine.start();
        } catch (Exception e) {
            System.err.println("Аудио недоступно: " + e.getMessage());
            tempLine = null;
        }
        this.line = tempLine;

        thread = new Thread(this::audioLoop, "SoundEngine");
        thread.setDaemon(true);
        if (line != null) thread.start();
    }

    public void setTension(float t) {
        this.tension = Math.max(0f, Math.min(1f, t));
    }

    public void triggerStep() {
        stepEnv = 1.0f;
        lastStepTrigger = 1.0f;
    }

    public void triggerPickup() {
        pickupEnv = 1.0f;
        phasePickup = 0;
    }

    public void triggerDoor() {
        doorEnv = 1.0f;
    }

    public void triggerScare() {
        scareEnv = 1.0f;
        phaseScare = 0;
    }

    public void stop() {
        running = false;
        try { thread.join(300); } catch (InterruptedException ignored) {}
        if (line != null) {
            line.stop();
            line.close();
        }
    }

    private void audioLoop() {
        byte[] buf = new byte[1024];
        double t = 0;

        while (running) {
            for (int i = 0; i < buf.length; i += 2) {
                // 1. Фоновый гул офиса/серверной (55Гц + 60Гц + шум)
                phaseHum += 2.0 * Math.PI * 55.0 / SAMPLE_RATE;
                phaseHum2 += 2.0 * Math.PI * 120.0 / SAMPLE_RATE;
                double hum = Math.sin(phaseHum) * 0.14 + Math.sin(phaseHum2) * 0.04;
                double noise = (rnd.nextDouble() * 2.0 - 1.0) * (0.015 + tension * 0.04);

                // 2. Сердцебиение / тревожный гул при приближении дрона
                double tensionSound = 0;
                if (tension > 0.05f) {
                    double beat = Math.pow(Math.max(0, Math.sin(t * (3.5 + tension * 6.0))), 6.0);
                    tensionSound = Math.sin(t * 48.0 * Math.PI * 2.0) * beat * tension * 0.45;
                }

                // 3. Шаги
                double stepSound = 0;
                if (stepEnv > 0.005f) {
                    stepEnv *= 0.9965f;
                    stepSound = (Math.sin(t * 85.0 * 2 * Math.PI) * 0.4 + (rnd.nextDouble() - 0.5) * 0.5) * stepEnv * 0.35;
                }

                // 4. Подбор предмета
                double pickupSound = 0;
                if (pickupEnv > 0.005f) {
                    pickupEnv *= 0.9985f;
                    phasePickup += 2.0 * Math.PI * (440.0 + (1.0 - pickupEnv) * 600.0) / SAMPLE_RATE;
                    pickupSound = Math.sin(phasePickup) * pickupEnv * 0.35;
                }

                // 5. Дверь
                double doorSound = 0;
                if (doorEnv > 0.005f) {
                    doorEnv *= 0.997f;
                    doorSound = ((rnd.nextDouble() - 0.5) * 0.6 + Math.sin(t * 65.0 * 2 * Math.PI) * 0.5) * doorEnv * 0.5;
                }

                // 6. Скример при поимке
                double scareSound = 0;
                if (scareEnv > 0.005f) {
                    scareEnv *= 0.9992f;
                    phaseScare += 2.0 * Math.PI * (900.0 - (1.0 - scareEnv) * 700.0) / SAMPLE_RATE;
                    double saw = (phaseScare % (2.0 * Math.PI)) / Math.PI - 1.0;
                    scareSound = (saw * 0.55 + (rnd.nextDouble() - 0.5) * 0.8 + Math.sin(t * 42.0 * 2 * Math.PI) * 0.6) * scareEnv;
                }

                double sample = hum + noise + tensionSound + stepSound + pickupSound + doorSound + scareSound;
                sample = Math.max(-1.0, Math.min(1.0, sample));
                short pcm = (short) (sample * 32767);
                buf[i] = (byte) (pcm & 0xFF);
                buf[i + 1] = (byte) ((pcm >> 8) & 0xFF);
                t += 1.0 / SAMPLE_RATE;
            }
            try {
                line.write(buf, 0, buf.length);
            } catch (Exception e) {
                break;
            }
        }
    }
}