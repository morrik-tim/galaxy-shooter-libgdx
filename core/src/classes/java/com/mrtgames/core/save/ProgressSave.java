package com.mrtgames.core.save;

import static com.mrtgames.core.ui.Lang.tr;

import com.mrtgames.core.entities.player.progression.Evolution;
import com.mrtgames.core.entities.player.progression.ShipProgress;
import com.mrtgames.core.entities.player.progression.Loadout;
import com.mrtgames.core.entities.player.progression.RunStats;
import com.mrtgames.core.coop.GameDataDirectory;
import com.mrtgames.core.coop.GameMode;
import com.mrtgames.core.spawning.rivals.Rival;
import com.mrtgames.core.spawning.rivals.RivalFleet;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.function.LongSupplier;

/** Единый профиль игрока. Рекорд обновляется независимо от снимка на старте волны. */
public final class ProgressSave {
    private static final int CHECKPOINT_VERSION = 22;
    private static final String PROFILE_HEADER = "4|";
    private final Path file;
    private int bestScore;
    private Checkpoint checkpoint;
    private enum LoadState { RETRY, READY, UNSUPPORTED }
    private LoadState state = LoadState.RETRY;
    private enum Pending { NONE, SCORE, RETRY }
    private Pending pending = Pending.NONE;
    private final LongSupplier clock;
    private long deadline;
    private static final long SCORE_INTERVAL_NANOS = 1_000_000_000L;
    private static final long RETRY_INTERVAL_NANOS = 500_000_000L;

    public ProgressSave() {
        this(GameDataDirectory.resolve(GameDataDirectory.profileName()));
    }

    /** Сетевой стенд не использует профили одиночных забегов. */
    public static ProgressSave coop() throws IOException {
        Path dir = Files.createDirectories(GameDataDirectory.resolve("coop-lab"));
        return new ProgressSave(dir.resolve("progress.sav"));
    }

    ProgressSave(Path file) {
        this(file, System::nanoTime);
    }

    ProgressSave(Path file, LongSupplier clock) {
        this.file = file;
        this.clock = clock;
        tryLoad();
    }

    public boolean ready() { return state == LoadState.READY; }

    public String statusMessage() {
        return state == LoadState.RETRY ? tr("progresssave.retrying_save") : tr("progresssave.newer_save_version");
    }

    private void tryLoad() {
        try {
            load();
        } catch (IOException e) {
            if (deadline == 0) System.err.println("Не удалось загрузить профиль: " + e.getMessage());
            deadline = clock.getAsLong() + RETRY_INTERVAL_NANOS;
        }
    }

    public record Checkpoint(int waveNumber, int score, int lives, int powerLevel, int power, int speed,
            GameMode gameMode, int ammo, int armor, boolean mouseAim, long runSeed,
            ShipProgress.Snapshot ship, RivalFleet fleet, int missiles) {
        public Checkpoint(int waveNumber,int score,int lives,int powerLevel,int power,int speed,GameMode mode,
                int ammo,int armor,boolean mouseAim,long seed,ShipProgress.Snapshot ship,RivalFleet fleet) {
            this(waveNumber,score,lives,powerLevel,power,speed,mode,ammo,armor,mouseAim,seed,ship,fleet,1);
        }
        public Checkpoint {
            // В старых сборках Lab конечный запас записывался для всех сложностей.
            if (gameMode != null && !gameMode.hasLimitedAmmo()) ammo = gameMode.getStartingAmmo();
            if (missiles < 0) throw new IllegalArgumentException();
        }
        public Rival rival() { return fleet.leader(); }
        public Checkpoint(int waveNumber, int score, int lives, int powerLevel, int power, int speed,
                GameMode mode, int ammo, int armor, boolean mouseAim, Rival rival, long seed, ShipProgress.Snapshot ship) {
            this(waveNumber, score, lives, powerLevel, power, speed, mode, ammo, armor, mouseAim, seed, ship, RivalFleet.legacy(rival));
        }
        public Checkpoint(int waveNumber, int score, int lives, int powerLevel, int power, int speed,
                GameMode mode, int ammo, int armor, boolean mouseAim, Rival rival, long seed) {
            this(waveNumber, score, lives, powerLevel, power, speed, mode, ammo, armor, mouseAim, rival,
                    seed, ShipProgress.legacy(mode, lives));
        }

        public Checkpoint(int waveNumber, int score, int lives, int powerLevel, int power, int speed,
                GameMode mode, int ammo, int armor, boolean mouseAim) {
            this(waveNumber, score, lives, powerLevel, power, speed, mode, ammo, armor, mouseAim, null, 0L);
        }
    }

    public Checkpoint checkpoint() {
        return checkpoint;
    }

    public ArcadeScores scores() { return new ArcadeScores(file); }

    public int bestScore() {
        return bestScore;
    }

    public void updateBestScore(int score) {
        if (!ready() || score <= bestScore) return;
        bestScore = score;
        // Отсчитываем секунду от первого изменения. Серия попаданий не сдвигает срок.
        if (pending == Pending.NONE) {
            pending = Pending.SCORE;
            deadline = clock.getAsLong() + SCORE_INTERVAL_NANOS;
        }
    }

    public void save(Checkpoint next) {
        if (!ready() || next == null || isInvalid(next)) return;
        checkpoint = next;
        bestScore = Math.max(bestScore, next.score());
        writeCheckpoint();
    }

    /** Завершает забег, в том числе если последние очки начислены в момент столкновения. */
    public void clear(int finalScore) {
        if (!ready() || (checkpoint == null && finalScore <= bestScore && pending == Pending.NONE)) return;
        checkpoint = null;
        bestScore = Math.max(bestScore, finalScore);
        writeCheckpoint();
    }

    private void load() throws IOException {
        String data = Files.notExists(file) ? "" : Files.readString(file).trim();
        boolean unified = data.startsWith(PROFILE_HEADER);
        if (unified) {
            String[] lines = data.split("\n", 2);
            bestScore = Math.max(0, parseScore(lines[0].substring(PROFILE_HEADER.length()).trim()));
            if (lines.length == 2) {
                String line = lines[1].trim();
                String version = line.split("\\|", 2)[0];
                if (version.matches("[0-9]+") && (version.length() > 2
                        || parseScore(version) > CHECKPOINT_VERSION)) {
                    state = LoadState.UNSUPPORTED;
                    return;
                }
                checkpoint = decode(line);
            }
        } else if (!data.isEmpty()) {
            if (data.matches("(?s)[0-9]+\\|.*") && !data.matches("(?s)[123]\\|.*")) {
                state = LoadState.UNSUPPORTED;
                return;
            }
            checkpoint = decode(data);
        }
        if (checkpoint != null) bestScore = Math.max(bestScore, checkpoint.score());

        state = LoadState.READY;
        // Переносим оба старых формата рекорда только после успешной записи профиля.
        // Старый общий рекорд принадлежит стабильному профилю.
        if (file.getFileName().toString().equals("experimental.sav")) return;
        Path score = file.resolveSibling("rec.score");
        Path legacy = file.resolveSibling("rec.txt");
        int previous = readScore(score);
        int oldest = readScore(legacy);
        bestScore = Math.max(bestScore, Math.max(previous, oldest));
        if ((!unified || previous >= 0 || oldest >= 0) && write()) {
            if (previous >= 0) removeMigrated(score);
            if (oldest >= 0) removeMigrated(legacy);
        }
    }

    private static void removeMigrated(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            System.err.println("Не удалось удалить старый файл рекорда: " + e.getMessage());
        }
    }

    private static int readScore(Path path) {
        if (!Files.isRegularFile(path)) return -1;
        try {
            return parseScore(Files.readString(path).trim());
        } catch (IOException e) {
            System.err.println("Не удалось перенести рекорд: " + e.getMessage());
            return -1;
        }
    }

    private static int parseScore(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Вторая строка использует прежний формат волны. Ошибка в ней не сбрасывает рекорд. */
    private static Checkpoint decode(String line) {
        try {
            String[] values = line.split("\\|", -1);
            int formatVersion = Integer.parseInt(values[0]);
            Checkpoint checkpoint;
            if (formatVersion == 1 && values.length == 7) {
                checkpoint = new Checkpoint(
                        Integer.parseInt(values[1]),
                        Integer.parseInt(values[2]),
                        Integer.parseInt(values[3]),
                        Integer.parseInt(values[4]),
                        Integer.parseInt(values[5]),
                        Integer.parseInt(values[6]),
                        GameMode.NORMAL,
                        GameMode.NORMAL.getStartingAmmo(),
                        0, false);
            } else if ((formatVersion == 2 && values.length == 10)
                    || (formatVersion == 3 && values.length == 11)
                    || (formatVersion == 4 && values.length == 14)
                    || (formatVersion == 5 && values.length == 15)
                    || (formatVersion == 6 && values.length == 16)
                    || (formatVersion == 7 && values.length == 25)
                    || (formatVersion == 8 && values.length == 26)
                    || (formatVersion == 9 && values.length == 27)
                    || (formatVersion == 10 && values.length == 31)
                    || (formatVersion == 11 && values.length == 33)
                    || (formatVersion == 12 && values.length == 35)
                    || (formatVersion == 13 && values.length == 36)
                    || (formatVersion == 14 && values.length == 37)
                    || (formatVersion == 15 && values.length == 38)
                    || (formatVersion == 16 && values.length == 39)
                    || ((formatVersion >= 17 && formatVersion <= 19) && values.length == 41
                    || (formatVersion == 20 && values.length == 42)
                    || ((formatVersion == 21 || formatVersion == 22) && (values.length == 41 || values.length == 42)))) {
                boolean legacyMouse = formatVersion == 2 && "MOUSE_TEST".equals(values[7]);
                GameMode mode = legacyMouse ? GameMode.NORMAL : GameMode.valueOf(values[7]);
                int lives = Integer.parseInt(values[3]);
                ShipProgress.Snapshot ship;
                if (formatVersion < 7) {
                    ship = ShipProgress.legacy(mode, lives);
                } else {
                    if (!values[18].equals("0") && !values[18].equals("1")) return null;
                    ship = new ShipProgress.Snapshot(Arrays.stream(values, 19, 25).map(Integer::valueOf).toList(),
                            Integer.parseInt(values[16]), Integer.parseInt(values[17]), mode.hasLimitedAmmo() && values[18].equals("1"),
                            formatVersion < 9 || values[26].equals("-") ? java.util.List.of()
                                    : Arrays.stream(values[26].split(",", -1)).map(Evolution.Hull::valueOf).toList(),
                            formatVersion < 10 ? java.util.List.of(0, 0, 0, 0)
                                    : Arrays.stream(values, 27, 31).map(Integer::valueOf).toList(),
                            formatVersion >= 11 ? Integer.parseInt(values[31]) : 0,
                            formatVersion >= 11 ? Integer.parseInt(values[32]) : 0,
                            formatVersion >= 12 ? Integer.parseInt(values[33]) : 0,
                            formatVersion >= 12 ? Integer.parseInt(values[34]) : 0,
                            formatVersion >= 15 && !values[37].equals("-") ? Loadout.decode(values[37]) : Loadout.STOCK,
                            formatVersion >= 16 ? RunStats.Snapshot.decode(values[38], values.length == 42 ? values[41] : null) : RunStats.EMPTY,
                            formatVersion >= 17 ? Integer.parseInt(values[39]) : 0,
                            formatVersion >= 17 ? Integer.parseInt(values[40]) : 0);
                }
                checkpoint = new Checkpoint(
                        Integer.parseInt(values[1]), Integer.parseInt(values[2]), lives,
                        Integer.parseInt(values[4]), Integer.parseInt(values[5]), Integer.parseInt(values[6]), mode,
                        Integer.parseInt(values[8]),
                        Integer.parseInt(values[9]),
                        legacyMouse || (formatVersion >= 3 && "MOUSE".equals(values[10])),
                        formatVersion >= 5 ? Long.parseLong(values[14]) : 0L, ship,
                        formatVersion >= 13 ? RivalFleet.decode(values[35]) : RivalFleet.legacy(decodeRival(values, formatVersion)),
                        formatVersion >= 14 ? Integer.parseInt(values[36]) : 1);
            } else {
                return null;
            }
            return isInvalid(checkpoint) ? null : checkpoint;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Rival decodeRival(String[] values, int version) {
        if (version < 4 || "0".equals(values[11])) return null;
        int type = Integer.parseInt(values[11]);
        int rank = Integer.parseInt(values[12]);
        int level = Integer.parseInt(values[13]);
        long seed = version >= 6 ? Long.parseLong(values[15]) : 0L;
        return version < 8 ? new Rival(type, rank, level, seed)
                : new Rival(type, rank, level, seed, Rival.Title.valueOf(values[25]));
    }

    private static String encode(Checkpoint checkpoint) {
        Rival rival = checkpoint.rival();
        // Старый формат подходит, пока нет данных новых систем.
        String equipment = checkpoint.ship().loadout().encode();
        var stats = checkpoint.ship().stats();
        int pending = checkpoint.ship().pending();
        boolean specialized = checkpoint.fleet().specialized();
        boolean journal = !stats.history().isEmpty();
        boolean newSets = checkpoint.ship().loadout().usesNewSets();
        boolean wear = checkpoint.ship().loadout().hasWear() || stats.history().stream()
                .anyMatch(entry -> entry.before().worn() || entry.after().worn());
        boolean ranked = wear || newSets || checkpoint.ship().loadout().ranked();
        boolean detailed = specialized || ranked || pending > 0 || !stats.equals(RunStats.EMPTY);
        return (wear ? CHECKPOINT_VERSION : specialized ? 21 : journal ? 20 : newSets ? 19 : ranked ? 18 : pending > 0 ? 17 : detailed ? 16 : equipment.isEmpty() ? 14 : 15) + "|" + checkpoint.waveNumber() + "|" + checkpoint.score()
                + "|" + checkpoint.lives() + "|" + checkpoint.powerLevel() + "|" + checkpoint.power()
                + "|" + checkpoint.speed() + "|" + checkpoint.gameMode().name() + "|" + checkpoint.ammo()
                + "|" + checkpoint.armor() + "|" + (checkpoint.mouseAim() ? "MOUSE" : "KEYBOARD")
                + (rival == null ? "|0|0|0" : "|" + rival.type() + "|" + rival.rank() + "|" + rival.level())
                + "|" + checkpoint.runSeed() + "|" + (rival == null ? 0L : rival.shipSeed())
                + "|" + checkpoint.ship().xp() + "|" + checkpoint.ship().hp() + "|" + (checkpoint.ship().single() ? 1 : 0)
                + "|" + checkpoint.ship().levels().stream().map(String::valueOf).collect(java.util.stream.Collectors.joining("|"))
                + "|" + (rival == null ? "0" : rival.title().name())
                + "|" + (checkpoint.ship().history().isEmpty() ? "-" : checkpoint.ship().history().stream()
                        .map(Enum::name).collect(java.util.stream.Collectors.joining(",")))
                + "|" + checkpoint.ship().perks().stream().map(String::valueOf)
                        .collect(java.util.stream.Collectors.joining("|"))
                + "|" + checkpoint.ship().kills() + "|" + checkpoint.ship().bosses()
                + "|" + checkpoint.ship().breachThroughWave() + "|" + checkpoint.ship().scars() + "|" + checkpoint.fleet().encode() + "|" + checkpoint.missiles()
                + (detailed ? "|" + (equipment.isEmpty() ? "-" : equipment) + "|" + stats.encode()
                            : equipment.isEmpty() ? "" : "|" + equipment) + (specialized || journal || ranked || pending > 0 ? "|" + pending + "|" + checkpoint.ship().elite() : "")
                + (journal ? "|" + stats.encodeHistory() : "");
    }

    /** Смена волны и поражение не ждут таймера рекорда. Уважаем задержку после ошибки диска. */
    private void writeCheckpoint() {
        if (pending != Pending.RETRY || clock.getAsLong() - deadline >= 0) write();
    }

    /** Проверяем после шагов кадра, чтобы записать последнее состояние одним обращением. */
    public void processPending(boolean playing) {
        if (state == LoadState.RETRY) {
            if (clock.getAsLong() - deadline >= 0) tryLoad();
        } else if (pending != Pending.NONE
                && ((!playing && pending == Pending.SCORE) || clock.getAsLong() - deadline >= 0)) {
            write();
        }
    }

    /** Последняя попытка перед закрытием, даже если задержка после ошибки ещё не истекла. */
    public boolean pendingWrite() { return pending != Pending.NONE; }

    public void flushPendingWrite() {
        if (pending != Pending.NONE) write();
    }

    /** Сначала пишем рядом с профилем, затем заменяем его целиком. */
    private boolean write() {
        if (!ready()) return false;
        String contents = PROFILE_HEADER + bestScore;
        if (checkpoint != null) contents += "\n" + encode(checkpoint);
        try {
            Path temp = Files.createTempFile(file.getParent(), "progress.sav.", ".tmp");
            try {
                Files.writeString(temp, contents);
                try {
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
            pending = Pending.NONE;
            return true;
        } catch (IOException e) {
            if (pending != Pending.RETRY) System.err.println("Не удалось сохранить профиль: " + e);
            pending = Pending.RETRY;
            deadline = clock.getAsLong() + RETRY_INTERVAL_NANOS;
            return false;
        }
    }

    private static boolean isInvalid(Checkpoint checkpoint) {
        GameMode mode = checkpoint.gameMode();
        if (mode == null || checkpoint.waveNumber() < 1
                || checkpoint.score() < 0 || checkpoint.lives() < 1 || checkpoint.ship() == null
                || checkpoint.ship().hp() > checkpoint.ship().maxHp(mode)
                || checkpoint.lives() != (checkpoint.ship().hp() + ShipProgress.HIT - 1) / ShipProgress.HIT
                || checkpoint.armor() < 0 || checkpoint.armor() > checkpoint.ship().maxArmor(mode)
                || checkpoint.powerLevel() < 0 || checkpoint.powerLevel() > 5
                || checkpoint.power() < 0 || checkpoint.power() > 5
                || checkpoint.speed() < 3 || checkpoint.speed() > 6) return true;
        if (!mode.hasLimitedAmmo()) {
            return checkpoint.ammo() != mode.getStartingAmmo() || checkpoint.ship().single();
        }
        return checkpoint.ammo() < 0;
    }
}
