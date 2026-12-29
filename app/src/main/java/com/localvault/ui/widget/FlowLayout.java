package com.localvault.ui.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/**
 * 简易流式布局：子视图从左到右排列，一行放不下时自动换行。
 * 仅用于标签、分类这类短文本块，不处理权重与边距属性。
 */
public class FlowLayout extends ViewGroup {

    private final int horizontalGap;
    private final int verticalGap;

    public FlowLayout(Context context) {
        this(context, null);
    }

    public FlowLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        float density = getResources().getDisplayMetrics().density;
        horizontalGap = (int) (6 * density);
        verticalGap = (int) (6 * density);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int childWidthSpec = MeasureSpec.makeMeasureSpec(widthSize, MeasureSpec.AT_MOST);
        int childHeightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
        int lineWidth = 0;
        int lineHeight = 0;
        int usedWidth = 0;
        int usedHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            measureChild(child, childWidthSpec, childHeightSpec);
            int childWidth = child.getMeasuredWidth();
            int childHeight = child.getMeasuredHeight();
            if (lineWidth > 0 && lineWidth + horizontalGap + childWidth > widthSize) {
                usedWidth = Math.max(usedWidth, lineWidth);
                usedHeight += lineHeight + verticalGap;
                lineWidth = childWidth;
                lineHeight = childHeight;
            } else {
                lineWidth += (lineWidth > 0 ? horizontalGap : 0) + childWidth;
                lineHeight = Math.max(lineHeight, childHeight);
            }
        }
        usedWidth = Math.max(usedWidth, lineWidth);
        usedHeight += lineHeight;
        setMeasuredDimension(resolveSize(usedWidth, widthMeasureSpec),
                resolveSize(usedHeight, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int widthSize = right - left;
        int x = 0;
        int y = 0;
        int lineHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            int childWidth = child.getMeasuredWidth();
            int childHeight = child.getMeasuredHeight();
            if (x > 0 && x + horizontalGap + childWidth > widthSize) {
                x = 0;
                y += lineHeight + verticalGap;
                lineHeight = 0;
            }
            if (x > 0) {
                x += horizontalGap;
            }
            child.layout(x, y, x + childWidth, y + childHeight);
            x += childWidth;
            lineHeight = Math.max(lineHeight, childHeight);
        }
    }
}
