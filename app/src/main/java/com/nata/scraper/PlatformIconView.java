package com.nata.scraper;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/**
 * Ikon platform digambar sendiri di Canvas (v1.9.1): bentuk
 * menyerupai logo tiap layanan supaya langsung kebaca, tapi
 * digambar dari primitif orisinal — bukan aset logo unduhan.
 */
final class PlatformIconView extends View {
    private final String key;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    PlatformIconView(Context context, String key) {
        super(context);
        this.key = key;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float s = Math.min(getWidth(), getHeight());
        float x = (getWidth() - s) / 2f;
        float y = (getHeight() - s) / 2f;
        c.save();
        c.translate(x, y);
        c.scale(s / 48f, s / 48f);
        drawIcon(c);
        c.restore();
    }

    private void fill(int color) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    private void stroke(int color, float width) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);
    }

    private void roundRect(Canvas c, float l, float t, float r, float b,
                           float radius, int color) {
        fill(color);
        c.drawRoundRect(new RectF(l, t, r, b), radius, radius, paint);
    }

    private void circle(Canvas c, float cx, float cy, float r, int color) {
        fill(color);
        c.drawCircle(cx, cy, r, paint);
    }

    private void letter(Canvas c, String text, float cx, float cy,
                        float size, int color) {
        fill(color);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(size);
        paint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = paint.getFontMetrics();
        c.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, paint);
    }

    /** Nada musik: kepala elips + tangkai + bendera lengkung. */
    private void note(Canvas c, int color, float dx) {
        stroke(color, 4.2f);
        Path p = new Path();
        p.moveTo(31 + dx, 10);
        p.cubicTo(34 + dx, 15, 38 + dx, 17, 41 + dx, 17);
        c.drawPath(p, paint);
        stroke(color, 4.2f);
        c.drawLine(31 + dx, 10, 31 + dx, 33, paint);
        fill(color);
        c.save();
        c.rotate(-18, 24 + dx, 35);
        c.drawOval(new RectF(16 + dx, 29, 32 + dx, 41), paint);
        c.restore();
    }

    private void drawIcon(Canvas c) {
        switch (key) {
            case "tiktok":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF111116);
                note(c, 0xFF25F4EE, -2.2f);
                note(c, 0xFFFE2C55, 2.2f);
                note(c, Color.WHITE, 0);
                break;
            case "instagram": {
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(4, 44, 44, 4,
                        new int[]{0xFFFEDA75, 0xFFFA7E1E, 0xFFD62976,
                                0xFF962FBF, 0xFF4F5BD5},
                        null, Shader.TileMode.CLAMP));
                c.drawRoundRect(new RectF(2, 2, 46, 46), 13, 13, paint);
                paint.setShader(null);
                stroke(Color.WHITE, 3.4f);
                c.drawRoundRect(new RectF(11, 11, 37, 37), 10, 10, paint);
                c.drawCircle(24, 24, 7.5f, paint);
                circle(c, 33.5f, 14.5f, 2.2f, Color.WHITE);
                break;
            }
            case "threads":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF101010);
                stroke(Color.WHITE, 3.6f);
                c.drawArc(new RectF(10, 9, 39, 40), -60, 300, false, paint);
                c.drawArc(new RectF(17, 17, 32, 33), 120, 300, false, paint);
                c.drawLine(29, 31, 35, 38, paint);
                break;
            case "spotify":
                circle(c, 24, 24, 22, 0xFF1DB954);
                stroke(0xFF101010, 3.8f);
                c.drawArc(new RectF(11, 12, 39, 34), 200, 140, false, paint);
                c.drawArc(new RectF(13, 18, 37, 38), 200, 140, false, paint);
                c.drawArc(new RectF(15, 24, 35, 41), 200, 140, false, paint);
                break;
            case "x":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF000000);
                stroke(Color.WHITE, 5f);
                c.drawLine(14, 13, 34, 35, paint);
                c.drawLine(34, 13, 14, 35, paint);
                break;
            case "facebook":
                circle(c, 24, 24, 22, 0xFF1877F2);
                letter(c, "f", 26, 30, 38, Color.WHITE);
                break;
            case "pinterest":
                circle(c, 24, 24, 22, 0xFFE60023);
                letter(c, "P", 24, 25, 30, Color.WHITE);
                break;
            case "reddit":
                circle(c, 24, 26, 20, 0xFFFF4500);
                stroke(Color.WHITE, 3f);
                c.drawLine(26, 12, 36, 7, paint);
                circle(c, 38, 7, 3.4f, Color.WHITE);
                circle(c, 24, 27, 12, Color.WHITE);
                circle(c, 19, 25, 2.4f, 0xFFFF4500);
                circle(c, 29, 25, 2.4f, 0xFFFF4500);
                stroke(0xFFFF4500, 2.6f);
                c.drawArc(new RectF(17, 26, 31, 36), 20, 140, false, paint);
                break;
            case "soundcloud":
                roundRect(c, 2, 2, 46, 46, 12, 0xFFFF5500);
                fill(Color.WHITE);
                for (int i = 0; i < 4; i++) {
                    float bx = 9 + i * 4.5f;
                    float top = 26 - i * 3.5f;
                    c.drawRoundRect(new RectF(bx, top, bx + 3, 36),
                            1.5f, 1.5f, paint);
                }
                circle(c, 31, 29, 8, Color.WHITE);
                fill(Color.WHITE);
                c.drawRect(24, 29, 40, 36, paint);
                break;
            case "bandcamp":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF1DA0C3);
                fill(Color.WHITE);
                Path bc = new Path();
                bc.moveTo(15, 33);
                bc.lineTo(24, 15);
                bc.lineTo(39, 15);
                bc.lineTo(30, 33);
                bc.close();
                c.drawPath(bc, paint);
                break;
            case "bilibili":
                roundRect(c, 4, 13, 44, 42, 9, 0xFFFB7299);
                stroke(0xFFFB7299, 3.6f);
                c.drawLine(24, 13, 14, 5, paint);
                c.drawLine(24, 13, 34, 5, paint);
                circle(c, 17, 26, 2.8f, Color.WHITE);
                circle(c, 31, 26, 2.8f, Color.WHITE);
                stroke(Color.WHITE, 3f);
                c.drawArc(new RectF(18, 27, 30, 37), 20, 140, false, paint);
                break;
            case "douyin":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF161823);
                note(c, 0xFF25F4EE, -2.2f);
                note(c, 0xFFFE2C55, 2.2f);
                note(c, Color.WHITE, 0);
                break;
            case "rednote":
                roundRect(c, 2, 2, 46, 46, 12, 0xFFFF2442);
                stroke(Color.WHITE, 3.6f);
                c.drawRoundRect(new RectF(13, 10, 35, 38), 5, 5, paint);
                c.drawLine(19, 19, 29, 19, paint);
                c.drawLine(19, 26, 29, 26, paint);
                c.drawLine(19, 33, 25, 33, paint);
                break;
            case "pixiv":
                circle(c, 24, 24, 22, 0xFF0096FA);
                letter(c, "P", 24, 25, 30, Color.WHITE);
                break;
            case "terabox":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF4A6CF7);
                fill(Color.WHITE);
                circle(c, 19, 27, 8, Color.WHITE);
                circle(c, 30, 23, 9, Color.WHITE);
                c.drawRect(13, 27, 38, 35, paint);
                break;
            case "mediafire": {
                roundRect(c, 2, 2, 46, 46, 12, 0xFF1299F3);
                fill(Color.WHITE);
                Path flame = new Path();
                flame.moveTo(24, 7);
                flame.cubicTo(31, 16, 36, 21, 36, 29);
                flame.cubicTo(36, 37, 31, 42, 24, 42);
                flame.cubicTo(17, 42, 12, 37, 12, 29);
                flame.cubicTo(12, 22, 18, 17, 24, 7);
                c.drawPath(flame, paint);
                circle(c, 24, 32, 5, 0xFF1299F3);
                break;
            }
            case "sfile":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF2E9E6B);
                fill(Color.WHITE);
                Path folder = new Path();
                folder.moveTo(9, 15);
                folder.lineTo(20, 15);
                folder.lineTo(24, 20);
                folder.lineTo(39, 20);
                folder.lineTo(39, 36);
                folder.lineTo(9, 36);
                folder.close();
                c.drawPath(folder, paint);
                letter(c, "S", 24, 29, 17, 0xFF2E9E6B);
                break;
            case "pixeldrain":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF7C4DFF);
                fill(Color.WHITE);
                int[][] px = {{0,0},{1,0},{2,1},{0,1},{1,2},{2,2},{0,3},{2,3}};
                for (int[] p : px) {
                    c.drawRect(13 + p[0] * 8, 10 + p[1] * 8,
                            19 + p[0] * 8, 16 + p[1] * 8, paint);
                }
                break;
            case "catbox":
                roundRect(c, 2, 2, 46, 46, 12, 0xFF5B8C5A);
                fill(Color.WHITE);
                Path earL = new Path();
                earL.moveTo(13, 20); earL.lineTo(15, 9); earL.lineTo(23, 16);
                earL.close();
                c.drawPath(earL, paint);
                Path earR = new Path();
                earR.moveTo(35, 20); earR.lineTo(33, 9); earR.lineTo(25, 16);
                earR.close();
                c.drawPath(earR, paint);
                circle(c, 24, 27, 13, Color.WHITE);
                circle(c, 19, 26, 2.2f, 0xFF5B8C5A);
                circle(c, 29, 26, 2.2f, 0xFF5B8C5A);
                stroke(0xFF5B8C5A, 2.4f);
                c.drawArc(new RectF(19, 28, 29, 36), 20, 140, false, paint);
                break;
            case "drive": {
                fill(0xFFFFC107);
                Path left = new Path();
                left.moveTo(17, 8); left.lineTo(28, 8);
                left.lineTo(39, 28); left.lineTo(28, 28);
                left.close();
                c.drawPath(left, paint);
                fill(0xFF34A853);
                Path right = new Path();
                right.moveTo(28, 8); right.lineTo(39, 28);
                right.lineTo(34, 37); right.lineTo(23, 17);
                right.close();
                c.drawPath(right, paint);
                fill(0xFF4285F4);
                Path bottom = new Path();
                bottom.moveTo(9, 37); bottom.lineTo(14, 28);
                bottom.lineTo(39, 28); bottom.lineTo(34, 37);
                bottom.close();
                c.drawPath(bottom, paint);
                break;
            }
            case "youtube":
                roundRect(c, 2, 9, 46, 39, 10, 0xFFFF0000);
                fill(Color.WHITE);
                Path play = new Path();
                play.moveTo(20, 17);
                play.lineTo(33, 24);
                play.lineTo(20, 31);
                play.close();
                c.drawPath(play, paint);
                break;
            default:
                roundRect(c, 2, 2, 46, 46, 12, 0xFF444455);
                break;
        }
    }
}
