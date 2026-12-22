package com.example.chess;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

public class MainActivity extends Activity {
    private static final int GREEN = 0xFF2F855A, BLUE = 0xFF2B6CB0, GREY = 0xFF4A5568;
    private ChessView board;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        showMenu();
    }

    @Override
    protected void onDestroy() {
        leaveGame();
        super.onDestroy();
    }

    private void showMenu() {
        leaveGame();
        LinearLayout root = screen();
        TextView title = new TextView(this);
        title.setText("Chess");
        title.setTextSize(48);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        item(root, "Computer: Easy", GREEN, v -> startGame(1));
        item(root, "Computer: Medium", GREEN, v -> startGame(2));
        item(root, "Computer: Hard", GREEN, v -> startGame(3));
        item(root, "2 players on this phone", BLUE, v -> startGame(0));
        show(root);
    }

    private void startGame(int level) {
        board = new ChessView(this);
        board.level = level;
        LinearLayout root = screen();
        root.addView(board, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout row = new LinearLayout(this);
        item(row, "Undo", BLUE, v -> board.undo());
        item(row, "New game", GREEN, v -> board.reset());
        item(row, "Menu", GREY, v -> showMenu());
        root.addView(row);
        show(root);
    }

    private void leaveGame() {
        if (board != null) board.reset();
    }

    private LinearLayout screen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF1A202C);
        root.setFitsSystemWindows(true);
        return root;
    }

    private void show(View root) {
        setContentView(root);
        root.requestApplyInsets();
    }

    private void item(LinearLayout parent, String text, int color, View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(17);
        button.setTextColor(Color.WHITE);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(24);
        button.setBackground(shape);
        button.setOnClickListener(click);
        boolean inRow = parent.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(inRow ? 0 : -1, -2, inRow ? 1 : 0);
        p.setMargins(inRow ? 8 : 48, 12, inRow ? 8 : 48, 12);
        parent.addView(button, p);
    }
}
