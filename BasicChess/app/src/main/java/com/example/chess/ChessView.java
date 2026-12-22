package com.example.chess;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** Board, rules and drawing. Uppercase = white, lowercase = black, '.' = empty. */
public class ChessView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Integer> targets = new ArrayList<>();
    private char[] b;
    private boolean[] moved;
    private boolean white, over;
    private int selected, enPassant;
    private float cell, left;
    private String status;

    public ChessView(Context context) {
        super(context);
        reset();
    }

    private static class Snapshot {
        char[] b; boolean[] moved; boolean white; int enPassant, from, to;
    }
    private static final int[] VALUES = {100, 320, 330, 500, 900, 0};
    int level;    // computer (Black): 0 off, 1 easy, 2 medium, 3 hard
    private final Deque<Snapshot> history = new ArrayDeque<>();
    private final Runnable computer = this::computerMove;
    private int lastFrom, lastTo;
    private float offsetY;

    public void reset() {
        removeCallbacks(computer);
        history.clear();
        b = ("rnbqkbnr" + "pppppppp" + "........" + "........"
                + "........" + "........" + "PPPPPPPP" + "RNBQKBNR").toCharArray();
        moved = new boolean[64];
        white = true;
        over = false;
        selected = enPassant = lastFrom = lastTo = -1;
        targets.clear();
        status = "White to move";
        invalidate();
    }

    void undo() {
        if (history.isEmpty()) return;
        removeCallbacks(computer);
        restore(history.pop());
        if (level > 0 && !white && !history.isEmpty()) restore(history.pop());
        selected = -1;
        targets.clear();
        updateStatus();
        invalidate();
    }

    private Snapshot save() {
        Snapshot s = new Snapshot();
        s.b = b.clone(); s.moved = moved.clone(); s.white = white;
        s.enPassant = enPassant; s.from = lastFrom; s.to = lastTo;
        return s;
    }

    private void restore(Snapshot s) {
        b = s.b; moved = s.moved; white = s.white;
        enPassant = s.enPassant; lastFrom = s.from; lastTo = s.to;
    }

    // ---------- Rules ----------
    private static boolean isWhite(char p) { return Character.isUpperCase(p); }

    private boolean clear(int from, int to) {
        int step = Integer.signum(to / 8 - from / 8) * 8 + Integer.signum(to % 8 - from % 8);
        for (int s = from + step; s != to; s += step) if (b[s] != '.') return false;
        return true;
    }

    private boolean attacks(int from, int to) {
        int dr = to / 8 - from / 8, dc = to % 8 - from % 8;
        int ar = Math.abs(dr), ac = Math.abs(dc);
        switch (Character.toLowerCase(b[from])) {
            case 'p': return ac == 1 && dr == (isWhite(b[from]) ? -1 : 1);
            case 'n': return ar * ac == 2;
            case 'k': return Math.max(ar, ac) == 1;
            case 'b': return ar == ac && clear(from, to);
            case 'r': return (dr == 0 || dc == 0) && clear(from, to);
            case 'q': return (ar == ac || dr == 0 || dc == 0) && clear(from, to);
            default: return false;
        }
    }

    private boolean attacked(int square, boolean byWhite) {
        for (int i = 0; i < 64; i++)
            if (b[i] != '.' && isWhite(b[i]) == byWhite && attacks(i, square)) return true;
        return false;
    }

    private boolean inCheck(boolean side) {
        for (int i = 0; i < 64; i++)
            if (b[i] == (side ? 'K' : 'k')) return attacked(i, !side);
        return false;
    }

    private boolean canCastle(int king, int to) {
        boolean side = isWhite(b[king]);
        if (king != (side ? 60 : 4) || moved[king] || attacked(king, !side)) return false;
        int rook = to > king ? king + 3 : king - 4;
        return !moved[rook] && b[rook] == (side ? 'R' : 'r') && clear(king, rook)
                && !attacked((king + to) / 2, !side);
    }

    private boolean canMove(int from, int to) {
        char p = b[from];
        if (b[to] != '.' && isWhite(b[to]) == isWhite(p)) return false;
        char type = Character.toLowerCase(p);
        if (type == 'p') {
            int dir = isWhite(p) ? -8 : 8;
            if (to == from + dir) return b[to] == '.';
            if (to == from + 2 * dir)
                return from / 8 == (isWhite(p) ? 6 : 1) && b[from + dir] == '.' && b[to] == '.';
            return attacks(from, to) && (b[to] != '.' || to == enPassant);
        }
        if (type == 'k' && from / 8 == to / 8 && Math.abs(to - from) == 2)
            return canCastle(from, to);
        return attacks(from, to);
    }

    /** Moves pieces, including en passant, castling and promotion to queen. */
    private void apply(int from, int to) {
        char p = b[from];
        char type = Character.toLowerCase(p);
        if (type == 'p' && to == enPassant) b[to + (isWhite(p) ? 8 : -8)] = '.';
        if (type == 'k' && Math.abs(to - from) == 2) {
            int rook = to > from ? from + 3 : from - 4;
            b[(from + to) / 2] = b[rook];
            b[rook] = '.';
        }
        b[to] = type == 'p' && (to < 8 || to > 55) ? (isWhite(p) ? 'Q' : 'q') : p;
        b[from] = '.';
    }

    private boolean legal(int from, int to) {
        if (!canMove(from, to)) return false;
        char[] saved = b.clone();
        boolean side = isWhite(b[from]);
        apply(from, to);
        boolean safe = !inCheck(side);
        b = saved;
        return safe;
    }

    private boolean hasMoves() {
        for (int f = 0; f < 64; f++) {
            if (b[f] == '.' || isWhite(b[f]) != white) continue;
            for (int t = 0; t < 64; t++) if (legal(f, t)) return true;
        }
        return false;
    }

    private void move(int from, int to) {
        boolean pawn = Character.toLowerCase(b[from]) == 'p';
        apply(from, to);
        moved[from] = moved[to] = true;
        enPassant = pawn && Math.abs(to - from) == 16 ? (from + to) / 2 : -1;
        white = !white;
        lastFrom = from;
        lastTo = to;
    }

    private void updateStatus() {
        boolean check = inCheck(white);
        over = !hasMoves();
        status = over ? (check ? "Checkmate! " + (white ? "Black" : "White") + " wins" : "Stalemate: draw")
                : (white ? "White" : "Black") + " to move" + (check ? " (check)" : "");
    }

    private void play(int from, int to) {
        history.push(save());
        move(from, to);
        updateStatus();
        if (level > 0 && !white && !over) {
            status = "Computer is thinking\u2026";
            postDelayed(computer, 300);
        }
    }

    // ---------- Computer player ----------
    private List<int[]> moves() {
        List<int[]> list = new ArrayList<>();
        for (int f = 0; f < 64; f++) {
            if (b[f] == '.' || isWhite(b[f]) != white) continue;
            for (int t = 0; t < 64; t++)
                if (legal(f, t)) list.add(b[t] == '.' ? list.size() : 0, new int[]{f, t});
        }
        return list;
    }

    private int evaluate() {
        int score = 0;
        for (int i = 0; i < 64; i++) {
            if (b[i] == '.') continue;
            int type = "pnbrqk".indexOf(Character.toLowerCase(b[i]));
            int v = VALUES[type];
            if (type < 5) v += 14 - Math.abs(2 * (i / 8) - 7) - Math.abs(2 * (i % 8) - 7);
            score += isWhite(b[i]) == white ? v : -v;
        }
        return score;
    }

    private int search(int depth, int alpha, int beta) {
        if (depth == 0) return evaluate();
        List<int[]> list = moves();
        if (list.isEmpty()) return inCheck(white) ? -100000 - depth : 0;
        for (int[] m : list) {
            Snapshot s = save();
            move(m[0], m[1]);
            int score = -search(depth - 1, -beta, -alpha);
            restore(s);
            if (score >= beta) return score;
            alpha = Math.max(alpha, score);
        }
        return alpha;
    }

    private void computerMove() {
        List<int[]> list = moves();
        Collections.shuffle(list);
        int[] best = list.get(0);
        int top = -1000000;
        if (level > 1) for (int[] m : list) {
            Snapshot s = save();
            move(m[0], m[1]);
            int score = -search(level == 3 ? 3 : 1, -1000000, -top);
            restore(s);
            if (score > top) { top = score; best = m; }
        }
        play(best[0], best[1]);
        invalidate();
    }

    // ---------- Drawing and touch ----------
    @Override
    protected void onDraw(Canvas c) {
        cell = Math.min(getWidth() / 8f, getHeight() / 9f);
        left = (getWidth() - 8 * cell) / 2;
        offsetY = (getHeight() - 9 * cell) / 2;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setTextSize(cell * 0.45f);
        c.drawText(status, getWidth() / 2f, offsetY + cell * 0.65f, paint);
        int checked = inCheck(white) ? (white ? 'K' : 'k') : 0;
        for (int i = 0; i < 64; i++) {
            float x = left + (i % 8) * cell, y = offsetY + cell + (i / 8) * cell;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(i == selected ? 0xFFF6F669 : b[i] == checked ? 0xFFE5625E
                    : i == lastFrom || i == lastTo ? 0xFFCDD26A
                    : (i / 8 + i % 8) % 2 == 0 ? 0xFFF0D9B5 : 0xFFB58863);
            c.drawRect(x, y, x + cell, y + cell, paint);
            if (b[i] != '.') {
                // \uFE0E asks for the text symbol instead of an emoji
                String glyph = "\u265A\u265B\u265C\u265D\u265E\u265F"
                        .charAt("kqrbnp".indexOf(Character.toLowerCase(b[i]))) + "\uFE0E";
                paint.setTextSize(cell * 0.75f);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(cell * 0.05f);
                paint.setColor(Color.BLACK);
                c.drawText(glyph, x + cell / 2, y + cell * 0.77f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(isWhite(b[i]) ? Color.WHITE : Color.BLACK);
                c.drawText(glyph, x + cell / 2, y + cell * 0.77f, paint);
            }
            if (targets.contains(i)) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x77000000);
                c.drawCircle(x + cell / 2, y + cell / 2, cell * 0.15f, paint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_DOWN || over || cell == 0
                || (level > 0 && !white)) return true;
        int col = (int) Math.floor((e.getX() - left) / cell);
        int row = (int) Math.floor((e.getY() - offsetY) / cell) - 1;
        if (col < 0 || col > 7 || row < 0 || row > 7) return true;
        int square = row * 8 + col;
        if (targets.contains(square)) {
            play(selected, square);
            selected = -1;
            targets.clear();
        } else {
            selected = -1;
            targets.clear();
            if (b[square] != '.' && isWhite(b[square]) == white) {
                selected = square;
                for (int t = 0; t < 64; t++) if (legal(square, t)) targets.add(t);
            }
        }
        invalidate();
        return true;
    }
}
