package com.mrtgames.core.audio;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.UnsupportedAudioFileException;

/** Загружает звуковой ресурс один раз, чтобы не открывать файл во время игрового кадра. */
public class Audio {
    private final String track;
    private final double volume;
    private final long timerDuration;
    private Clip clip;
    private Clip overlapClip;
    private FloatControl volumeControl;
    private FloatControl overlapVolumeControl;
    private long timerStartedAt;
    private boolean preparationAttempted;
    private boolean overlapPreparationAttempted;

    public Audio(String track, double volume) {
        this(track, volume, 0L);
    }

    public Audio(String track, double volume, long timerDuration) {
        this.track = track;
        this.volume = volume;
        this.timerDuration = timerDuration;
    }

    /** Заранее открывает аудиоклип; метод вызывается при запуске игры, а не в цикле кадров. */
    public boolean prepare() {
        if (clip != null && clip.isOpen()) return true;
        if (preparationAttempted) return false;
        preparationAttempted = true;

        try {
            clip = loadClip();
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                volumeControl = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            }
            setVolume();
            return true;
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException | IllegalArgumentException e) {
            System.err.println("Could not load audio resource " + track + ": " + e.getMessage());
            return false;
        }
    }

    /** Загружает второй голос для коротких звуков, которые могут перекрываться при быстрой стрельбе. */
    public boolean prepareOverlapVoice() {
        if (overlapClip != null && overlapClip.isOpen()) return true;
        if (overlapPreparationAttempted || !ensurePrepared()) return false;
        overlapPreparationAttempted = true;

        try {
            overlapClip = loadClip();
            if (overlapClip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                overlapVolumeControl = (FloatControl) overlapClip.getControl(FloatControl.Type.MASTER_GAIN);
            }
            setVolume();
            return true;
        } catch (UnsupportedAudioFileException | IOException | LineUnavailableException | IllegalArgumentException e) {
            System.err.println("Could not load additional audio voice for " + track + ": " + e.getMessage());
            return false;
        }
    }

    public boolean isPlaying() {
        return isClipRunning(clip) || isClipRunning(overlapClip);
    }

    /** Запускает подготовленный клип с начала. */
    public void sound() {
        play();
    }

    /** Останавливает текущий звук и запускает клип с начала. */
    public void play() {
        if (!ensurePrepared()) return;
        clip.stop();
        clip.setFramePosition(0);
        clip.start();
        timerStartedAt = 0L;
    }

    /** Проигрывает звук в свободном голосе, не обрывая хвост предыдущего выстрела. */
    public void playPolyphonic() {
        if (!ensurePrepared()) return;
        Clip voice = !isClipRunning(clip) ? clip
                : overlapClip != null && overlapClip.isOpen() && !overlapClip.isRunning() ? overlapClip : null;
        if (voice == null) return;
        voice.setFramePosition(0);
        voice.start();
        timerStartedAt = 0L;
    }

    /** Воспроизводит подготовленный клип по кругу, пока его явно не остановят. */
    public void loop() {
        if (!ensurePrepared()) return;
        stopOverlapVoice();
        clip.stop();
        clip.setFramePosition(0);
        clip.loop(Clip.LOOP_CONTINUOUSLY);
    }

    /** Старое имя метода, оставленное для совместимости с восстановленными классами. */
    public void repeat() {
        loop();
    }

    /** Старое имя метода, оставленное для совместимости с восстановленными классами. */
    public void repeatt() {
        loop();
    }

    /** Останавливает воспроизведение, но оставляет клип загруженным для следующего вызова. */
    public void stop() {
        if (clip != null && clip.isOpen()) {
            clip.stop();
            clip.setFramePosition(0);
        }
        stopOverlapVoice();
        timerStartedAt = 0L;
    }

    /** Ограничивает громкость диапазоном 0–1 и переводит её в диапазон аудиоустройства. */
    public void setVolume() {
        double clamped = Math.max(0.0, Math.min(1.0, volume));
        setVolume(volumeControl, clamped);
        setVolume(overlapVolumeControl, clamped);
    }

    /** Останавливает звук по таймеру, если для этого клипа задана длительность. */
    public void timer_play() {
        if (timerDuration <= 0L || !isPlaying()) return;
        long now = System.currentTimeMillis();
        if (timerStartedAt == 0L) timerStartedAt = now;
        if (now - timerStartedAt >= timerDuration) stop();
    }

    /** Останавливает клип и закрывает аудиолинию, освобождая системный ресурс. */
    public void dispose() {
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
        }
        if (overlapClip != null) {
            overlapClip.stop();
            overlapClip.close();
            overlapClip = null;
        }
        volumeControl = null;
        overlapVolumeControl = null;
        timerStartedAt = 0L;
    }

    /** Готовит клип при первом воспроизведении, если его не загрузили заранее. */
    private boolean ensurePrepared() {
        return (clip != null && clip.isOpen()) || prepare();
    }

    private Clip loadClip() throws IOException, UnsupportedAudioFileException, LineUnavailableException {
        try (InputStream resource = getClass().getResourceAsStream(track)) {
            if (resource == null) throw new IOException("Resource not found: " + track);
            try (BufferedInputStream buffered = new BufferedInputStream(resource);
                 AudioInputStream audioInput = AudioSystem.getAudioInputStream(buffered)) {
                Clip preparedClip = AudioSystem.getClip();
                preparedClip.open(audioInput);
                return preparedClip;
            }
        }
    }

    private static boolean isClipRunning(Clip candidate) {
        return candidate != null && candidate.isOpen() && candidate.isRunning();
    }

    private void stopOverlapVoice() {
        if (overlapClip != null && overlapClip.isOpen()) {
            overlapClip.stop();
            overlapClip.setFramePosition(0);
        }
    }

    private static void setVolume(FloatControl control, double linearVolume) {
        if (control == null) return;
        float targetGain = linearVolume <= 0.0
                ? control.getMinimum()
                : (float) (20.0 * Math.log10(linearVolume));
        targetGain = Math.max(control.getMinimum(), Math.min(control.getMaximum(), targetGain));
        control.setValue(targetGain);
    }
}
