package cn.suisheng.prompt;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int INK = 0xfff7f8ff;
    static final int MUTED = 0xffb2b5c2;
    static final int BLUE = 0xff087aff;
    static final int TINT = 0xffa9c1ff;
    static final int READ = 0xff94969f;
    static final int FILL = 0xff303c57;
    static final int CARD = 0xff24252b;
    static final int MATCH = -1;
    static final int WRAP = -2;
    final Context context;
    final int ink, muted, card, tint, fill, background;
    final boolean dark;

    Ui(Context context) {
        this.context = context;
        int night = context.getResources().getConfiguration().uiMode & 0x30;
        int theme = context.getSharedPreferences("prompt", 0).getInt("theme", 0);
        dark = context instanceof FloatingService || theme == 2 || (theme == 0 && night == 0x20);
        ink = dark ? INK : 0xff1d1d1f;
        muted = dark ? MUTED : 0xff646671;
        card = dark ? CARD : 0xffffffff;
        tint = dark ? TINT : 0xff0066d6;
        fill = dark ? FILL : 0xffe7f2ff;
        background = dark ? 0xff111216 : 0xfff5f5f7;
    }

    int dp(float n) {
        return Math.round(n * context.getResources().getDisplayMetrics().density);
    }

    GradientDrawable box(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    static int shade(int percent) {
        return (Math.round(percent * 2.55f) << 24) | 0x0008090e;
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    LinearLayout row() {
        LinearLayout layout = new LinearLayout(context);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    TextView label(String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    ImageView icon(int res, String title, int inset) {
        ImageView view = new ImageView(context);
        view.setImageResource(res);
        view.setContentDescription(title);
        pad(view, inset, inset);
        return view;
    }

    void pad(View v, int horizontal, int vertical) {
        v.setPadding(dp(horizontal), dp(vertical), dp(horizontal), dp(vertical));
    }

    void line(LinearLayout parent, View v, int gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.topMargin = dp(gap);
        parent.addView(v, p);
    }

    static void flex(LinearLayout parent, View child) {
        parent.addView(child, new LinearLayout.LayoutParams(0, WRAP, 1));
    }
}
