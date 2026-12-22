package local.bmo.companion;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Menú temporal en dos columnas. No añade controles al rostro ni a los paneles. */
final class BmoMenu {
    private final Activity activity;
    private final Dialog dialog;
    private final LinearLayout left,right;
    final LinearLayout root;
    private final float density;
    private LinearLayout modeRow;
    private int modeCount;
    BmoMenu(Activity activity,String status,Runnable dismissed) {
        this.activity=activity;density=activity.getResources().getDisplayMetrics().density;
        dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(24),dp(15),dp(24),dp(12));
        GradientDrawable bg=new GradientDrawable();bg.setColor(UiTheme.BASE);bg.setCornerRadius(dp(22));root.setBackground(bg);
        LinearLayout heading=new LinearLayout(activity);heading.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names=new LinearLayout(activity);names.setOrientation(LinearLayout.VERTICAL);
        names.addView(text("BMO",26,UiTheme.WHITE));names.addView(text(status,11,UiTheme.MUTED));
        heading.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=text("×",28,UiTheme.MUTED);close.setGravity(Gravity.CENTER);close.setContentDescription("Volver a BMO");close.setOnClickListener(v->dialog.dismiss());
        heading.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48)));root.addView(heading);
        LinearLayout columns=new LinearLayout(activity);columns.setPadding(0,dp(10),0,0);
        left=column(columns);View space=new View(activity);columns.addView(space,new LinearLayout.LayoutParams(dp(25),1));right=column(columns);
        root.addView(columns,new LinearLayout.LayoutParams(-1,0,1));dialog.setContentView(root);
        dialog.setOnDismissListener(d->dismissed.run());
    }
    private LinearLayout column(LinearLayout parent) {
        ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);
        LinearLayout column=new LinearLayout(activity);column.setOrientation(LinearLayout.VERTICAL);scroll.addView(column);
        parent.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));return column;
    }
    private TextView text(String value,int size,int color) {TextView t=new TextView(activity);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setFontFeatureSettings("kern");return t;}
    private int dp(int value) {return Math.round(density*value);}
    void section(boolean modes,String value) {TextView t=text(value,10,UiTheme.ACCENT);t.setLetterSpacing(.11f);t.setPadding(dp(9),dp(12),0,dp(5));(modes?left:right).addView(t);}
    void mode(String title,String description,boolean selected,Runnable action) {
        if(modeCount++%2==0) {modeRow=new LinearLayout(activity);modeRow.setPadding(0,0,0,dp(6));left.addView(modeRow);}
        LinearLayout cell=new LinearLayout(activity);cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER_VERTICAL);cell.setPadding(dp(10),dp(6),dp(7),dp(6));
        GradientDrawable bg=new GradientDrawable();bg.setColor(selected?Color.rgb(29,47,37):Color.rgb(15,24,19));bg.setCornerRadius(dp(12));cell.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(45,161,218,184)),bg,null));
        TextView name=text(title,14,selected?UiTheme.ACCENT:UiTheme.WHITE);name.setSingleLine(true);cell.addView(name);
        TextView subtitle=text(description,10,UiTheme.MUTED);subtitle.setSingleLine(true);cell.addView(subtitle);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(58),1);params.setMargins(0,0,dp(5),0);modeRow.addView(cell,params);
        cell.setFocusable(true);cell.setContentDescription(title+". "+description);cell.setOnClickListener(v->{dialog.dismiss();action.run();});
    }
    void item(boolean modes,String mark,String title,String detail,boolean selected,Runnable action) {
        LinearLayout row=new LinearLayout(activity);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(9),dp(modes?4:7),dp(9),dp(modes?4:7));row.setMinimumHeight(dp(modes?40:48));
        GradientDrawable base=new GradientDrawable();base.setColor(selected?Color.rgb(26,43,34):Color.TRANSPARENT);base.setCornerRadius(dp(12));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(40,161,218,184)),base,null));
        TextView icon=text(mark,17,selected?UiTheme.ACCENT:UiTheme.MUTED);icon.setGravity(Gravity.CENTER);row.addView(icon,new LinearLayout.LayoutParams(dp(37),dp(modes?28:36)));
        LinearLayout labels=new LinearLayout(activity);labels.setOrientation(LinearLayout.VERTICAL);TextView name=text(title,15,UiTheme.WHITE);labels.addView(name);
        if(!detail.isEmpty()) {TextView desc=text(detail,11,UiTheme.MUTED);desc.setMaxLines(modes?1:2);labels.addView(desc);}
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));row.setContentDescription(title+(detail.isEmpty()?"":". "+detail));row.setFocusable(true);
        row.setOnClickListener(v->{dialog.dismiss();action.run();});(modes?left:right).addView(row);
    }
    void show() {
        dialog.show();Window window=dialog.getWindow();if(window==null)return;
        window.setBackgroundDrawableResource(android.R.color.transparent);window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams p=window.getAttributes();p.width=(int)(activity.getResources().getDisplayMetrics().widthPixels*.92f);p.height=(int)(activity.getResources().getDisplayMetrics().heightPixels*.9f);p.dimAmount=.6f;window.setAttributes(p);
        window.setDecorFitsSystemWindows(false);WindowInsetsController insets=window.getInsetsController();if(insets!=null)insets.hide(WindowInsets.Type.systemBars());
        window.getDecorView().setAlpha(0);window.getDecorView().animate().alpha(1).setDuration(180).start();
    }
}
