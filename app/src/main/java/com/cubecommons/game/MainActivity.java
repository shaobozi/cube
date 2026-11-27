package com.cubecommons.game;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Map;
import java.util.TreeMap;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = 0xff101b29;
    private static final int PANEL = 0xff172637;
    private static final int INK = 0xffe7f2fa;
    private static final int[] COLORS = {0xff63e6be, 0xffffb86b, 0xffa5a7ff, 0xfff388b1};

    private SharedPreferences save;
    private int player;
    private TextView status;
    private BoardView board;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        save = getSharedPreferences("board", MODE_PRIVATE);
        player = save.getInt("player", 0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BACKGROUND);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(12), dp(20), dp(12));
        header.setBackgroundColor(PANEL);
        header.addView(label("Cube Commons", 25));
        status = label("", 14);
        header.addView(status);
        root.addView(header);

        board = new BoardView(this);
        root.addView(board, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(12), dp(8), dp(12), dp(8));
        footer.setBackgroundColor(PANEL);
        TextView help = label("Tap to place   /   Drag to pan   /   Pinch to zoom", 12);
        help.setGravity(Gravity.CENTER);
        footer.addView(help);

        LinearLayout actions = new LinearLayout(this);
        Button center = new Button(this);
        center.setText("Center view");
        center.setOnClickListener(view -> board.centerView());
        actions.addView(center, new LinearLayout.LayoutParams(0, -2, 1));
        Button next = new Button(this);
        next.setText("Next player");
        next.setOnClickListener(view -> {
            player = (player + 1) % COLORS.length;
            save.edit().putInt("player", player).apply();
            updateStatus();
        });
        actions.addView(next, new LinearLayout.LayoutParams(0, -2, 1));
        footer.addView(actions);
        root.addView(footer);
        setContentView(root);
        updateStatus();
    }

    private TextView label(String value, int size) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(INK);
        return view;
    }

    private void updateStatus() {
        status.setText("Player " + (player + 1) + "   /   " + board.cubes.size() + " cubes   /   256 x 256 units");
        status.setTextColor(COLORS[player]);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class BoardView extends View {
        private static final int HALF = 128;
        private static final int WIDTH = 2 * HALF;
        private static final int CELL_COUNT = WIDTH * WIDTH;
        private static final float SLOPE = 0.5f;
        private static final float HEIGHT = 1.224745f;

        private final TreeMap<Integer, Cube> cubes = new TreeMap<>();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final ScaleGestureDetector pinch;
        private final int touchSlop;
        private Shader backdrop;
        private float scale = dp(25);
        private float panX;
        private float panY;
        private float downX;
        private float downY;
        private float lastX;
        private float lastY;
        private boolean moved;
        private boolean multitouch;

        BoardView(Context context) {
            super(context);
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            for (Map.Entry<String, ?> entry : save.getAll().entrySet()) {
                String key = entry.getKey();
                if (key.startsWith("cube:") && entry.getValue() instanceof Integer) {
                    int index = Integer.parseInt(key.substring(5));
                    int owner = (Integer) entry.getValue();
                    Cube cube = new Cube(index / WIDTH - HALF, index % WIDTH - HALF, owner);
                    cubes.put(depthKey(cube.x, cube.z), cube);
                }
            }
            pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    float previous = scale;
                    scale = Math.max(dp(4), Math.min(dp(80), scale * detector.getScaleFactor()));
                    float ratio = scale / previous;
                    panX += (detector.getFocusX() - originX()) * (1 - ratio);
                    panY += (detector.getFocusY() - originY()) * (1 - ratio);
                    constrainPan();
                    invalidate();
                    return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
        }

        private void centerView() {
            panX = 0;
            panY = 0;
            scale = dp(25);
            invalidate();
        }

        // Draw from the back of the plane toward the camera, with a stable order within each row.
        private int depthKey(int x, int z) {
            return (x + z + WIDTH) * CELL_COUNT + (x + HALF) * WIDTH + z + HALF;
        }

        private float originX() {
            return getWidth() * 0.5f + panX;
        }

        private float originY() {
            return getHeight() * 0.52f + panY;
        }

        private float screenX(float x, float z) {
            return originX() + (x - z) * scale;
        }

        private float screenY(float x, float y, float z) {
            return originY() + ((x + z) * SLOPE - y * HEIGHT) * scale;
        }

        private float cellX(float sx, float sy) {
            return ((sx - originX()) + (sy - originY()) / SLOPE) / (2 * scale);
        }

        private float cellZ(float sx, float sy) {
            return (-(sx - originX()) + (sy - originY()) / SLOPE) / (2 * scale);
        }

        // Keep the center of the viewport over the playable plane.
        private void constrainPan() {
            float sx = getWidth() * 0.5f;
            float sy = getHeight() * 0.5f;
            float x = Math.max(-HALF, Math.min(HALF, cellX(sx, sy)));
            float z = Math.max(-HALF, Math.min(HALF, cellZ(sx, sy)));
            panX += sx - screenX(x, z);
            panY += sy - screenY(x, 0, z);
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            backdrop = new LinearGradient(0, 0, 0, Math.max(1, height),
                    0xff233f52, BACKGROUND, Shader.TileMode.CLAMP);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            // Draw the floor and grid before drawing any cubes.
            paint.setShader(backdrop);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            paint.setShader(null);
            quad(canvas, 0xff203649,
                    screenX(-HALF, -HALF), screenY(-HALF, 0, -HALF),
                    screenX(HALF, -HALF), screenY(HALF, 0, -HALF),
                    screenX(HALF, HALF), screenY(HALF, 0, HALF),
                    screenX(-HALF, HALF), screenY(-HALF, 0, HALF));

            for (int line = -HALF; line <= HALF; line++) {
                paint.setColor(line == 0 ? 0xff678e9f : line % 8 == 0 ? 0xff416478 : 0xff2c485b);
                paint.setStrokeWidth(line == 0 ? dp(2) : dp(1));
                canvas.drawLine(screenX(line, -HALF), screenY(line, 0, -HALF),
                        screenX(line, HALF), screenY(line, 0, HALF), paint);
                canvas.drawLine(screenX(-HALF, line), screenY(-HALF, 0, line),
                        screenX(HALF, line), screenY(HALF, 0, line), paint);
            }

            // Skip cubes whose projected bounds lie outside the viewport.
            for (Cube cube : cubes.values()) {
                float sx = screenX(cube.x, cube.z);
                float sy = screenY(cube.x, 0, cube.z);
                if (sx + scale >= 0 && sx - scale <= getWidth()
                        && sy + scale >= 0 && sy - HEIGHT * scale <= getHeight()) {
                    drawCube(canvas, sx, sy, COLORS[cube.owner]);
                }
            }
        }

        private void drawCube(Canvas canvas, float center, float ground, int color) {
            float left = center - scale;
            float right = center + scale;
            float top = ground - HEIGHT * scale;
            float middle = top + SLOPE * scale;
            float front = middle + SLOPE * scale;
            float groundMiddle = ground + SLOPE * scale;
            float groundFront = groundMiddle + SLOPE * scale;
            quad(canvas, shade(color, 0.58f), left, middle, center, front, center, groundFront, left, groundMiddle);
            quad(canvas, shade(color, 0.78f), center, front, right, middle, right, groundMiddle, center, groundFront);
            quad(canvas, color, center, top, right, middle, center, front, left, middle);
        }

        private int shade(int color, float factor) {
            return Color.rgb((int) (Color.red(color) * factor), (int) (Color.green(color) * factor),
                    (int) (Color.blue(color) * factor));
        }

        private void quad(Canvas canvas, int color, float ax, float ay, float bx, float by,
                          float cx, float cy, float dx, float dy) {
            path.rewind();
            path.moveTo(ax, ay);
            path.lineTo(bx, by);
            path.lineTo(cx, cy);
            path.lineTo(dx, dy);
            path.close();
            paint.setColor(color);
            canvas.drawPath(path, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            pinch.onTouchEvent(event);
            float x = event.getX();
            float y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = lastX = x;
                    downY = lastY = y;
                    moved = false;
                    multitouch = false;
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    multitouch = true;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!multitouch && (moved || Math.hypot(x - downX, y - downY) > touchSlop)) {
                        moved = true;
                        panX += x - lastX;
                        panY += y - lastY;
                        lastX = x;
                        lastY = y;
                        constrainPan();
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (!moved && !multitouch && Math.hypot(x - downX, y - downY) <= touchSlop) {
                        performClick();
                        place(x, y);
                    }
                    return true;
                default:
                    return true;
            }
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }

        private void place(float sx, float sy) {
            int x = (int) Math.floor(cellX(sx, sy));
            int z = (int) Math.floor(cellZ(sx, sy));
            if (x < -HALF || x >= HALF || z < -HALF || z >= HALF || hitsCube(sx, sy)) {
                return;
            }

            // The same integer cell identifies the cube in memory and on disk.
            cubes.put(depthKey(x, z), new Cube(x, z, player));
            int index = (x + HALF) * WIDTH + z + HALF;
            save.edit().putInt("cube:" + index, player).apply();
            updateStatus();
            invalidate();
        }

        // A vertical ray in screen space can cross only the cells between the floor and cube top.
        private boolean hitsCube(float sx, float sy) {
            int minX = (int) Math.floor(cellX(sx, sy));
            int minZ = (int) Math.floor(cellZ(sx, sy));
            int maxX = (int) Math.floor(cellX(sx, sy + HEIGHT * scale));
            int maxZ = (int) Math.floor(cellZ(sx, sy + HEIGHT * scale));
            for (int x = Math.max(-HALF, minX); x <= Math.min(HALF - 1, maxX); x++) {
                for (int z = Math.max(-HALF, minZ); z <= Math.min(HALF - 1, maxZ); z++) {
                    if (!cubes.containsKey(depthKey(x, z))) {
                        continue;
                    }
                    float offset = Math.abs(sx - screenX(x, z));
                    float ground = screenY(x, 0, z);
                    if (offset <= scale && sy >= ground - HEIGHT * scale + SLOPE * offset
                            && sy <= ground + scale - SLOPE * offset) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private static final class Cube {
        final int x;
        final int z;
        final int owner;

        Cube(int x, int z, int owner) {
            this.x = x;
            this.z = z;
            this.owner = owner;
        }
    }
}
