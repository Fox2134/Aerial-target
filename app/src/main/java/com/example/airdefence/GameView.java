package com.example.airdefence;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.AudioManager;
import android.media.SoundPool;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;
import android.view.Choreographer;
import androidx.annotation.NonNull;
import java.util.ArrayList;
import java.util.Random;

public class GameView extends View {

    private int health = 100;
    private int score = 0;
    private int level = 1;
    private int cannonAngle = 180;
    private boolean gameRunning = true;
    private boolean gameStarted = false;
    private final Random random = new Random();
    private final Paint paint = new Paint();

    private final ArrayList<Enemy> enemies = new ArrayList<>();
    private final ArrayList<Bullet> bullets = new ArrayList<>();
    private final ArrayList<Explosion> explosions = new ArrayList<>();

    private GameListener gameListener;
    private int enemiesToSpawn = 1;

    private String levelUpMessage = "";
    private float levelMessageAlpha = 0f;
    private boolean showingLevelMessage = false;

    private final Bitmap enemyBitmap;
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();

    // SoundPool для звуков
    private SoundPool soundPool;
    private int shootSoundId;
    private int explosionSoundId;
    private boolean soundsLoaded = false;

    // Для отслеживания изменений UI
    private int lastHealth = -1, lastScore = -1, lastLevel = -1;

    // Для синхронизации с 60 FPS
    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (gameRunning) {
                update();
                invalidate();
                Choreographer.getInstance().postFrameCallback(this);
            }
        }
    };

    public interface GameListener {
        void onGameOver(boolean win);
        void onUpdate(int health, int score, int level);
    }

    public void setGameListener(GameListener listener) {
        this.gameListener = listener;
    }

    public GameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setAntiAlias(true);

        // Загрузка и масштабирование битмапа (уменьшаем размер)
        Resources res = context.getResources();
        Bitmap original = BitmapFactory.decodeResource(res, R.drawable.samolet);
        enemyBitmap = Bitmap.createScaledBitmap(original, 200, 200, true); // Увеличили в 2 раза

        // Инициализация SoundPool
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            soundPool = new SoundPool.Builder().setMaxStreams(4).build();
        } else {
            soundPool = new SoundPool(4, AudioManager.STREAM_MUSIC, 0);
        }

        shootSoundId = soundPool.load(context, R.raw.vistril, 1);
        explosionSoundId = soundPool.load(context, R.raw.vzriv, 1);

        soundPool.setOnLoadCompleteListener((sp, sampleId, status) -> {
            if (status == 0) {
                soundsLoaded = true;
            }
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
    }

    @Override
    protected void onDetachedFromWindow() {
        setLayerType(View.LAYER_TYPE_NONE, null);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (!gameStarted) {
            startGame();
            gameStarted = true;
        }
    }

    private void startGame() {
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    private void update() {
        if (enemiesToSpawn > 0 && enemies.isEmpty()) {
            spawnWave();
        }

        final int height = getHeight();
        final int width = getWidth();

        // Обновляем врагов
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy enemy = enemies.get(i);
            enemy.move();

            if (enemy.getRect().top >= height) {
                health--;
                enemies.remove(i);
                if (health <= 0) {
                    endGame(false);
                    return;
                }
                continue;
            }

            boolean hit = false;
            for (int j = bullets.size() - 1; j >= 0; j--) {
                Bullet bullet = bullets.get(j);
                if (Rect.intersects(enemy.getRect(), bullet.getRect())) {
                    bullets.remove(j);
                    enemy.takeDamage();
                    hit = true;
                    if (enemy.isDestroyed()) {
                        playExplosionSound();
                        explosions.add(new Explosion(enemy.getRect().centerX(), enemy.getRect().centerY()));
                        enemies.remove(i);
                        score++;
                    }
                    break;
                }
            }
        }

        // Обновляем пули
        for (int i = bullets.size() - 1; i >= 0; i--) {
            Bullet bullet = bullets.get(i);
            bullet.move();
            if (bullet.getY() <= 0 || bullet.getY() >= height || bullet.getX() <= 0 || bullet.getX() >= width) {
                bullets.remove(i);
            }
        }

        // Обновляем взрывы
        for (int i = explosions.size() - 1; i >= 0; i--) {
            Explosion explosion = explosions.get(i);
            explosion.update();
            if (explosion.isFinished()) {
                explosions.remove(i);
            }
        }

        // Проверка завершения уровня
        if (enemies.isEmpty() && enemiesToSpawn == 0) {
            if (level >= 10) {
                endGame(true);
                return;
            }
            level++;
            enemiesToSpawn = (int) Math.pow(2, level - 1);
            showLevelUpMessage();
        }

        // Обновляем UI только при изменении
        if (health != lastHealth || score != lastScore || level != lastLevel) {
            if (gameListener != null) {
                gameListener.onUpdate(health, score, level);
            }
            lastHealth = health;
            lastScore = score;
            lastLevel = level;
        }
    }

    private void spawnWave() {
        int waveSize = Math.min(1 + random.nextInt(3), enemiesToSpawn);
        for (int i = 0; i < waveSize; i++) {
            spawnEnemy();
            enemiesToSpawn--;
        }

        if (enemiesToSpawn > 0) {
            postDelayed(this::spawnWave, 1000 + random.nextInt(2000));
        }
    }

    private void spawnEnemy() {
        int width = getWidth();
        int maxSize = 100;
        if (width <= maxSize) width = 400;

        int bound = width - maxSize;
        if (bound < 1) bound = 1;

        int x = random.nextInt(bound);
        enemies.add(new Enemy(x, -200));
    }

    private void showLevelUpMessage() {
        levelUpMessage = "Уровень " + level;
        levelMessageAlpha = 1f;
        showingLevelMessage = true;

        postDelayed(new Runnable() {
            float alpha = 1f;

            @Override
            public void run() {
                alpha -= 0.03f;
                levelMessageAlpha = alpha;
                if (alpha <= 0) {
                    showingLevelMessage = false;
                } else {
                    invalidate();
                    postDelayed(this, 50);
                }
            }
        }, 100);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        canvas.drawColor(Color.parseColor("#87CEEB"));

        int height = getHeight();
        int width = getWidth();

        if (height > 0) {
            paint.setColor(Color.GREEN);
            canvas.drawRect(0, height - 100, width, height, paint);
        }

        drawCannon(canvas);

        // Рисуем врагов
        for (Enemy enemy : enemies) {
            Rect rect = enemy.getRect();
            srcRect.set(0, 0, enemyBitmap.getWidth(), enemyBitmap.getHeight());
            dstRect.set(rect.left, rect.top, rect.right, rect.bottom);
            canvas.drawBitmap(enemyBitmap, srcRect, dstRect, paint);
        }

        // Рисуем пули
        paint.setColor(Color.RED);
        for (Bullet bullet : bullets) {
            canvas.drawCircle(bullet.getX(), bullet.getY(), 10, paint);
        }

        // Рисуем взрывы
        paint.setColor(Color.RED);
        for (Explosion explosion : explosions) {
            paint.setAlpha((int) (explosion.alpha * 255));
            canvas.drawCircle(explosion.x, explosion.y, explosion.radius, paint);
            paint.setAlpha(255);
        }

        // Сообщение уровня
        if (showingLevelMessage && !levelUpMessage.isEmpty()) {
            paint.setColor(Color.BLACK);
            paint.setTextSize(60f);
            paint.setAlpha((int) (levelMessageAlpha * 255));
            float textWidth = paint.measureText(levelUpMessage);
            float x = (width - textWidth) / 2f;
            float y = height / 2f;
            canvas.drawText(levelUpMessage, x, y, paint);
            paint.setAlpha(255);
        }
    }

    private void drawCannon(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        int centerX = width / 2;
        int centerY = height - 50;
        double angleRad = Math.toRadians(cannonAngle - 90);

        paint.setColor(Color.GRAY);
        canvas.drawCircle(centerX, centerY, 40, paint);

        int barrelLength = 100;
        int barrelEndX = centerX + (int) (barrelLength * Math.cos(angleRad));
        int barrelEndY = centerY - (int) (barrelLength * Math.sin(angleRad));

        paint.setColor(Color.GRAY);
        paint.setStrokeWidth(20);
        canvas.drawLine(centerX, centerY, barrelEndX, barrelEndY, paint);

        int laserLength = 200;
        int laserEndX = barrelEndX + (int) (laserLength * Math.cos(angleRad));
        int laserEndY = barrelEndY - (int) (laserLength * Math.sin(angleRad));

        paint.setColor(Color.RED);
        paint.setStrokeWidth(8);
        canvas.drawLine(barrelEndX, barrelEndY, laserEndX, laserEndY, paint);

        paint.setColor(Color.RED);
        canvas.drawCircle(laserEndX, laserEndY, 15, paint);
    }

    public void fireBullet() {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        int centerX = width / 2;
        int centerY = height - 50;
        double angleRad = Math.toRadians(cannonAngle - 90);
        int barrelLength = 100;

        int startX = centerX + (int) (barrelLength * Math.cos(angleRad));
        int startY = centerY - (int) (barrelLength * Math.sin(angleRad));

        bullets.add(new Bullet(startX, startY, cannonAngle));

        playShootSound();
    }

    private void playShootSound() {
        if (soundsLoaded) {
            soundPool.play(shootSoundId, 1.0f, 1.0f, 1, 0, 1.0f);
        }
    }

    private void playExplosionSound() {
        if (soundsLoaded) {
            soundPool.play(explosionSoundId, 1.0f, 1.0f, 1, 0, 1.0f);
        }
    }

    public void setCannonAngle(int angle) {
        this.cannonAngle = (angle % 360 + 360) % 360;
    }

    public void resetGame() {
        gameRunning = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
        removeCallbacks(null);

        releaseSounds();

        health = 100;
        score = 0;
        level = 1;
        enemiesToSpawn = 1;
        cannonAngle = 180;
        enemies.clear();
        bullets.clear();
        explosions.clear();
        showingLevelMessage = false;
        levelUpMessage = "";

        lastHealth = -1;
        lastScore = -1;
        lastLevel = -1;

        // Пересоздаём SoundPool
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            soundPool = new SoundPool.Builder().setMaxStreams(4).build();
        } else {
            soundPool = new SoundPool(4, AudioManager.STREAM_MUSIC, 0);
        }

        Context context = getContext();
        shootSoundId = soundPool.load(context, R.raw.vistril, 1);
        explosionSoundId = soundPool.load(context, R.raw.vzriv, 1);
        soundsLoaded = false;

        soundPool.setOnLoadCompleteListener((sp, sampleId, status) -> {
            if (status == 0) {
                soundsLoaded = true;
            }
        });

        gameRunning = true;
        gameStarted = false;
        startGame();
        invalidate();
    }

    public void pauseGame() {
        gameRunning = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
        removeCallbacks(null);
        releaseSounds();
    }

    public void resumeGame() {
        if (!gameRunning) {
            gameRunning = true;
            startGame();
            if (enemiesToSpawn > 0 && enemies.isEmpty()) {
                postDelayed(this::spawnWave, 1000);
            }
        }
    }

    private void endGame(boolean win) {
        gameRunning = false;
        Choreographer.getInstance().removeFrameCallback(frameCallback);
        removeCallbacks(null);
        releaseSounds();

        if (gameListener != null) {
            gameListener.onGameOver(win);
        }
    }

    private void releaseSounds() {
        if (soundPool != null) {
            soundPool.release();
            soundPool = null;
        }
    }

    // --- Враг ---
    private static class Enemy {
        private final Rect rect;
        private final int speed = 4;
        private int hp = 2;

        public Enemy(int x, int y) {
            rect = new Rect(x, y, x + 200, y + 200);
        }

        public void move() {
            rect.offset(0, speed);
        }

        public void takeDamage() {
            hp--;
        }

        public boolean isDestroyed() {
            return hp <= 0;
        }

        public Rect getRect() {
            return rect;
        }
    }

    // --- Пуля ---
    private static class Bullet {
        private float x, y;
        private final double angle;
        private final int speed = 25;
        private final Rect rect = new Rect();

        public Bullet(float startX, float startY, double cannonAngle) {
            this.x = startX;
            this.y = startY;
            this.angle = Math.toRadians(cannonAngle - 90);
        }

        public void move() {
            x += (float) (speed * Math.cos(angle));
            y -= (float) (speed * Math.sin(angle));
        }

        public Rect getRect() {
            int left = (int) x - 5;
            int top = (int) y - 5;
            int right = (int) x + 5;
            int bottom = (int) y + 5;
            rect.set(left, top, right, bottom);
            return rect;
        }

        public float getX() { return x; }
        public float getY() { return y; }
    }

    // --- Взрыв ---
    private static class Explosion {
        float x, y;
        float radius = 0f;
        float alpha = 1f;
        boolean finished = false;

        public Explosion(float x, float y) {
            this.x = x;
            this.y = y;
        }

        public void update() {
            radius += 8f;
            alpha -= 0.05f;
            if (alpha <= 0) finished = true;
        }

        public boolean isFinished() {
            return finished;
        }
    }
}