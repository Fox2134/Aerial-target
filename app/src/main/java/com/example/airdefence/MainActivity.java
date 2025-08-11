package com.example.airdefence;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import android.os.Bundle;
import android.os.Handler;
import android.view.MotionEvent;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;

public class MainActivity extends AppCompatActivity {
    private GameView gameView;
    private final Handler fireHandler = new Handler();
    private boolean isFiring = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Находим все элементы интерфейса
        gameView = findViewById(R.id.gameView);
        TextView healthText = findViewById(R.id.healthText);
        TextView scoreText = findViewById(R.id.scoreText);
        TextView levelText = findViewById(R.id.levelText);
        SeekBar rotationSeekBar = findViewById(R.id.rotationSeekBar);
        ImageButton fireButton = findViewById(R.id.fireButton);

        // Настройка угла пушки
        rotationSeekBar.setMax(359);
        rotationSeekBar.setProgress(180);

        rotationSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                gameView.setCannonAngle(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        // Автоматическая стрельба при удержании
        fireButton.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    startFiring();
                    return true;
                case MotionEvent.ACTION_UP:
                    stopFiring();
                    v.performClick();
                    return true;
            }
            return false;
        });

        // Подключаем слушатель обновлений
        gameView.setGameListener(new GameView.GameListener() {
            @Override
            public void onGameOver(boolean win) {
                showGameOverDialog(win);
            }

            @Override
            public void onUpdate(int health, int score, int level) {
                // Обновляем интерфейс
                healthText.setText(String.valueOf(health));       // только число
                scoreText.setText(String.valueOf(score));         // только число
                levelText.setText(getString(R.string.level_format, level));
            }
        });
    }

    private void startFiring() {
        isFiring = true;
        fireHandler.post(new Runnable() {
            @Override
            public void run() {
                if (isFiring) {
                    gameView.fireBullet();
                    fireHandler.postDelayed(this, 100); // Выстрел каждые 150 мс
                }
            }
        });
    }

    private void stopFiring() {
        isFiring = false;
        fireHandler.removeCallbacksAndMessages(null);
    }

    private void showGameOverDialog(boolean win) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(win ? getString(R.string.victory) : getString(R.string.defeat));
        builder.setMessage(win ? getString(R.string.victory_message) : getString(R.string.defeat_message));
        builder.setPositiveButton(R.string.restart, (dialog, which) -> {
            gameView.resetGame();
            dialog.dismiss();
        });
        builder.setCancelable(false);
        builder.show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        gameView.pauseGame();
    }

    @Override
    protected void onResume() {
        super.onResume();
        gameView.resumeGame();
    }
}