package com.fekozma.wallpaperchanger.views;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;

import androidx.appcompat.widget.AppCompatImageView;

public class ReframingImageView extends AppCompatImageView {

	private static final float MIN_SCALE = 0.5f;
	private static final float MAX_SCALE = 3.0f;

	private Matrix matrix = new Matrix();
	private Matrix savedMatrix = new Matrix();

	private static final int NONE = 0;
	private static final int DRAG = 1;
	private static final int ZOOM = 2;
	private int mode = NONE;

	private PointF start = new PointF();
	private PointF mid = new PointF();
	private float oldDist = 1f;
	private float currentScale = 1.0f;
	private float currentTranslateX = 0.0f;
	private float currentTranslateY = 0.0f;

	private ScaleGestureDetector scaleDetector;
	private OnFramingChangeListener framingChangeListener;

	public interface OnFramingChangeListener {
		void onFramingChanged(float offsetX, float offsetY, float scale);
	}

	public ReframingImageView(Context context) {
		super(context);
		init(context);
	}

	public ReframingImageView(Context context, AttributeSet attrs) {
		super(context, attrs);
		init(context);
	}

	public ReframingImageView(Context context, AttributeSet attrs, int defStyle) {
		super(context, attrs, defStyle);
		init(context);
	}

	private void init(Context context) {
		setScaleType(ScaleType.MATRIX);
		
		scaleDetector = new ScaleGestureDetector(context, new ScaleListener());
	}

	public void setOnFramingChangeListener(OnFramingChangeListener listener) {
		this.framingChangeListener = listener;
	}

	public void setFraming(float offsetX, float offsetY, float scale) {
		this.currentScale = scale;
		this.currentTranslateX = offsetX * getWidth();
		this.currentTranslateY = offsetY * getHeight();
		applyMatrix();
	}

	public void resetFraming() {
		currentScale = 1.0f;
		currentTranslateX = 0.0f;
		currentTranslateY = 0.0f;
		applyMatrix();
		notifyFramingChange();
	}

	private void applyMatrix() {
		matrix.reset();
		
		if (getDrawable() == null) {
			return;
		}

		// Calculate base scaling to fit image in view
		float viewWidth = getWidth();
		float viewHeight = getHeight();
		float drawableWidth = getDrawable().getIntrinsicWidth();
		float drawableHeight = getDrawable().getIntrinsicHeight();

		if (viewWidth == 0 || viewHeight == 0) {
			return;
		}

		float scaleX = viewWidth / drawableWidth;
		float scaleY = viewHeight / drawableHeight;
		float baseScale = Math.max(scaleX, scaleY);

		// Apply base scale to fill the view
		matrix.postScale(baseScale, baseScale);

		// Center the image
		float scaledWidth = drawableWidth * baseScale;
		float scaledHeight = drawableHeight * baseScale;
		float dx = (viewWidth - scaledWidth) / 2f;
		float dy = (viewHeight - scaledHeight) / 2f;
		matrix.postTranslate(dx, dy);

		// Apply user transformations
		matrix.postScale(currentScale, currentScale, viewWidth / 2f, viewHeight / 2f);
		matrix.postTranslate(currentTranslateX, currentTranslateY);

		setImageMatrix(matrix);
	}

	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		applyMatrix();
	}

	@Override
	public boolean onTouchEvent(MotionEvent event) {
		scaleDetector.onTouchEvent(event);

		PointF curr = new PointF(event.getX(), event.getY());

		switch (event.getAction() & MotionEvent.ACTION_MASK) {
			case MotionEvent.ACTION_DOWN:
				savedMatrix.set(matrix);
				start.set(curr);
				mode = DRAG;
				break;

			case MotionEvent.ACTION_POINTER_DOWN:
				oldDist = spacing(event);
				if (oldDist > 10f) {
					savedMatrix.set(matrix);
					midPoint(mid, event);
					mode = ZOOM;
				}
				break;

			case MotionEvent.ACTION_UP:
			case MotionEvent.ACTION_POINTER_UP:
				mode = NONE;
				notifyFramingChange();
				break;

			case MotionEvent.ACTION_MOVE:
				if (mode == DRAG) {
					float dx = curr.x - start.x;
					float dy = curr.y - start.y;
					
					// Apply bounds to keep image visible
					float[] bounds = calculatePanBounds();
					float newTranslateX = currentTranslateX + dx;
					float newTranslateY = currentTranslateY + dy;
					
					currentTranslateX = Math.max(bounds[0], Math.min(bounds[2], newTranslateX));
					currentTranslateY = Math.max(bounds[1], Math.min(bounds[3], newTranslateY));
					
					start.set(curr);
					applyMatrix();
				} else if (mode == ZOOM) {
					float newDist = spacing(event);
					if (newDist > 10f) {
						float scale = newDist / oldDist;
						float newScale = currentScale * scale;
						
						// Clamp scale
						if (newScale < MIN_SCALE) {
							scale = MIN_SCALE / currentScale;
							newScale = MIN_SCALE;
						} else if (newScale > MAX_SCALE) {
							scale = MAX_SCALE / currentScale;
							newScale = MAX_SCALE;
						}
						
						currentScale = newScale;
						oldDist = newDist;
						applyMatrix();
					}
				}
				break;
		}

		return true;
	}

	private class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
		@Override
		public boolean onScale(ScaleGestureDetector detector) {
			return true;
		}
	}

	private float[] calculatePanBounds() {
		if (getDrawable() == null) {
			return new float[]{-Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		}

		int imageWidth = getDrawable().getIntrinsicWidth();
		int imageHeight = getDrawable().getIntrinsicHeight();
		float viewWidth = getWidth();
		float viewHeight = getHeight();

		if (viewWidth == 0 || viewHeight == 0) {
			return new float[]{-Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
		}

		// Calculate base scale to fit image
		float scaleX = viewWidth / imageWidth;
		float scaleY = viewHeight / imageHeight;
		float baseScale = Math.max(scaleX, scaleY);
		
		// Calculate actual scaled dimensions
		float scaledWidth = imageWidth * baseScale * currentScale;
		float scaledHeight = imageHeight * baseScale * currentScale;

		// Calculate maximum allowed translation to keep image visible
		float maxTranslateX = Math.max(0, (scaledWidth - viewWidth) / 2f);
		float maxTranslateY = Math.max(0, (scaledHeight - viewHeight) / 2f);

		// Return bounds: [minX, minY, maxX, maxY]
		return new float[]{-maxTranslateX, -maxTranslateY, maxTranslateX, maxTranslateY};
	}

	private float spacing(MotionEvent event) {
		float x = event.getX(0) - event.getX(1);
		float y = event.getY(0) - event.getY(1);
		return (float) Math.sqrt(x * x + y * y);
	}

	private void midPoint(PointF point, MotionEvent event) {
		float x = event.getX(0) + event.getX(1);
		float y = event.getY(0) + event.getY(1);
		point.set(x / 2, y / 2);
	}

	private void notifyFramingChange() {
		if (framingChangeListener != null && getWidth() > 0 && getHeight() > 0) {
			// Normalize offsets to 0-1 range relative to view size
			float normalizedOffsetX = currentTranslateX / getWidth();
			float normalizedOffsetY = currentTranslateY / getHeight();
			framingChangeListener.onFramingChanged(normalizedOffsetX, normalizedOffsetY, currentScale);
		}
	}
}
