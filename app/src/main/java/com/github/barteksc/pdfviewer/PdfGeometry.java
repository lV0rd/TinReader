package com.github.barteksc.pdfviewer;

import android.graphics.PointF;
import android.view.View;
import android.view.ViewGroup;

import com.shockwave.pdfium.util.SizeF;

/**
 * TinReader's helper for finding which part of a PDF page is under your finger. It sits in the viewer
 * library's package because the page positions it needs aren't public there.
 */
public final class PdfGeometry {
    private PdfGeometry() {}

    /** A spot on a page: 0..1 from its top left corner. */
    public static final class Spot {
        public final int page;
        public final float x;
        public final float y;

        Spot(int page, float x, float y) {
            this.page = page;
            this.x = x;
            this.y = y;
        }
    }

    public static PDFView find(View v) {
        if (v instanceof PDFView) return (PDFView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                PDFView found = find(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    /** @param onPage keep to this page (for the far end of a drag), or -1 for the page under the point. */
    public static Spot at(PDFView view, PointF point, int onPage) {
        PdfFile file = view.pdfFile;
        if (file == null || view.isRecycled()) return null;
        float zoom = view.getZoom();
        float dx = point.x - view.getCurrentXOffset();
        float dy = point.y - view.getCurrentYOffset();
        boolean vertical = view.isSwipeVertical();
        int page = onPage >= 0 ? onPage : file.getPageAtOffset(vertical ? dy : dx, zoom);
        if (page < 0 || page >= file.getPagesCount()) return null;
        SizeF size = file.getScaledPageSize(page, zoom);
        float main = file.getPageOffset(page, zoom);
        float side = file.getSecondaryPageOffset(page, zoom);
        float x = (dx - (vertical ? side : main)) / size.getWidth();
        float y = (dy - (vertical ? main : side)) / size.getHeight();
        if (onPage < 0 && (x < 0 || x > 1 || y < 0 || y > 1)) return null;
        return new Spot(page, clamp(x), clamp(y));
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
