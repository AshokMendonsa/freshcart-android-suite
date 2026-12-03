package com.freshcart.admin.features.analytics;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class PredictiveGraphView extends View {

    private AnalyticsData data;
    
    // Paints
    private Paint linePaint;
    private Paint fillPaint;
    private Paint gridPaint;
    private Paint textPaint;
    private Paint pointPaint;
    private Paint tooltipBgPaint;
    private Paint tooltipTextPaint;
    private Paint indicatorPaint;

    // Interaction variables
    private int selectedIndex = -1;
    private float touchX = -1f;
    
    // Colors
    private int primaryColor = Color.parseColor("#10B981"); // Emerald Green
    private int accentColor = Color.parseColor("#D1FAE5"); // Light Emerald
    private int gridColor = Color.parseColor("#E5E7EB"); // Cool gray 200
    private int textColor = Color.parseColor("#4B5563"); // Gray 600

    public PredictiveGraphView(Context context) {
        super(context);
        init();
    }

    public PredictiveGraphView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PredictiveGraphView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        // Line Paint
        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(primaryColor);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(6f);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        // Fill Paint (Gradient)
        fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);

        // Grid Paint
        gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gridPaint.setColor(gridColor);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(2f);

        // Text Paint
        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(textColor);
        textPaint.setTextSize(26f);
        textPaint.setTextAlign(Paint.Align.CENTER);

        // Point Paint
        pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pointPaint.setColor(primaryColor);
        pointPaint.setStyle(Paint.Style.FILL);

        // Tooltip Background Paint
        tooltipBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tooltipBgPaint.setColor(Color.parseColor("#1F2937")); // Dark Gray 800
        tooltipBgPaint.setStyle(Paint.Style.FILL);

        // Tooltip Text Paint
        tooltipTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tooltipTextPaint.setColor(Color.WHITE);
        tooltipTextPaint.setTextSize(24f);
        tooltipTextPaint.setTextAlign(Paint.Align.CENTER);

        // Vertical Indicator Line Paint
        indicatorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        indicatorPaint.setColor(primaryColor);
        indicatorPaint.setStyle(Paint.Style.STROKE);
        indicatorPaint.setStrokeWidth(3f);
        indicatorPaint.setPathEffect(new android.graphics.DashPathEffect(new float[]{10f, 10f}, 0f));
    }

    public void setData(AnalyticsData data) {
        this.data = data;
        this.selectedIndex = -1;
        this.touchX = -1f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (data == null || data.getValues().isEmpty()) {
            // Draw empty state
            textPaint.setTextSize(32f);
            canvas.drawText("No predictive data available", getWidth() / 2f, getHeight() / 2f, textPaint);
            return;
        }

        List<Float> values = data.getValues();
        List<String> labels = data.getLabels();

        int width = getWidth();
        int height = getHeight();

        // Padding constants
        float paddingLeft = 60f;
        float paddingRight = 60f;
        float paddingTop = 80f;
        float paddingBottom = 60f;

        float chartWidth = width - paddingLeft - paddingRight;
        float chartHeight = height - paddingTop - paddingBottom;

        // Calculate max value
        float maxValue = 0f;
        for (float val : values) {
            if (val > maxValue) maxValue = val;
        }
        if (maxValue == 0) maxValue = 1f;

        // Grid spacing
        int gridCount = 4;
        for (int i = 0; i <= gridCount; i++) {
            float y = paddingTop + (chartHeight * i / gridCount);
            canvas.drawLine(paddingLeft, y, width - paddingRight, y, gridPaint);
        }

        // Project data points to coordinates
        List<Float> xCoords = new ArrayList<>();
        List<Float> yCoords = new ArrayList<>();
        int dataSize = values.size();

        for (int i = 0; i < dataSize; i++) {
            float x = paddingLeft + (chartWidth * i / (dataSize - 1));
            float y = paddingTop + chartHeight - (chartHeight * (values.get(i) / maxValue));
            xCoords.add(x);
            yCoords.add(y);
        }

        // Draw Area Fill Gradient (from chart line down to bottom grid line)
        Path fillPath = new Path();
        fillPath.moveTo(xCoords.get(0), paddingTop + chartHeight);
        for (int i = 0; i < dataSize; i++) {
            fillPath.lineTo(xCoords.get(i), yCoords.get(i));
        }
        fillPath.lineTo(xCoords.get(dataSize - 1), paddingTop + chartHeight);
        fillPath.close();

        // Setup Gradient Shader
        LinearGradient fillGradient = new LinearGradient(
                0, paddingTop, 0, paddingTop + chartHeight,
                accentColor, Color.parseColor("#FFFFFF"), Shader.TileMode.CLAMP);
        fillPaint.setShader(fillGradient);
        canvas.drawPath(fillPath, fillPaint);

        // Draw Spline/Line Graph
        Path linePath = new Path();
        linePath.moveTo(xCoords.get(0), yCoords.get(0));
        for (int i = 1; i < dataSize; i++) {
            // Cubic bezier control points for smooth line representation
            float prevX = xCoords.get(i - 1);
            float prevY = yCoords.get(i - 1);
            float currentX = xCoords.get(i);
            float currentY = yCoords.get(i);
            float controlX1 = prevX + (currentX - prevX) / 2f;
            float controlY1 = prevY;
            float controlX2 = prevX + (currentX - prevX) / 2f;
            float controlY2 = currentY;
            
            linePath.cubicTo(controlX1, controlY1, controlX2, controlY2, currentX, currentY);
        }
        canvas.drawPath(linePath, linePaint);

        // Draw Labels and Dots
        textPaint.setTextSize(24f);
        for (int i = 0; i < dataSize; i++) {
            float cx = xCoords.get(i);
            float cy = yCoords.get(i);

            // Draw circular node point
            canvas.drawCircle(cx, cy, 10f, pointPaint);
            
            // Draw x-axis label
            canvas.drawText(labels.get(i), cx, height - 10f, textPaint);
        }

        // Find nearest point based on touch input
        if (touchX >= 0) {
            float minDistance = Float.MAX_VALUE;
            int nearestIdx = -1;
            for (int i = 0; i < dataSize; i++) {
                float dist = Math.abs(xCoords.get(i) - touchX);
                if (dist < minDistance) {
                    minDistance = dist;
                    nearestIdx = i;
                }
            }
            selectedIndex = nearestIdx;
        }

        // Draw interactive tooltip selection
        if (selectedIndex >= 0 && selectedIndex < dataSize) {
            float selX = xCoords.get(selectedIndex);
            float selY = yCoords.get(selectedIndex);

            // Draw dashed vertical indicator line
            canvas.drawLine(selX, paddingTop, selX, paddingTop + chartHeight, indicatorPaint);

            // Draw outer glow circle
            Paint outerGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
            outerGlow.setColor(primaryColor);
            outerGlow.setAlpha(80);
            canvas.drawCircle(selX, selY, 20f, outerGlow);
            canvas.drawCircle(selX, selY, 8f, pointPaint);

            // Draw Tooltip Container
            String tooltipText = String.format("%.1f", values.get(selectedIndex)) + data.getMetricSuffix();
            float textWidth = tooltipTextPaint.measureText(tooltipText);
            float rectWidth = textWidth + 40f;
            float rectHeight = 50f;
            float rectX = Math.max(10f, Math.min(width - rectWidth - 10f, selX - rectWidth / 2f));
            float rectY = selY - 70f;

            if (rectY < 10f) {
                rectY = selY + 30f; // Shift tooltip below dot if it goes offscreen
            }

            RectF rect = new RectF(rectX, rectY, rectX + rectWidth, rectY + rectHeight);
            canvas.drawRoundRect(rect, 10f, 10f, tooltipBgPaint);
            canvas.drawText(tooltipText, rect.centerX(), rect.centerY() + 8f, tooltipTextPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                touchX = event.getX();
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touchX = -1f;
                selectedIndex = -1;
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }
}
