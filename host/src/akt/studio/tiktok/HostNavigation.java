package akt.studio.tiktok;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

final class HostNavigation implements Application.ActivityLifecycleCallbacks {
    private static final String SETTINGS = "com.ss.android.ugc.aweme.setting.ui.SettingContainerActivity";
    private static final String MAIN = "com.ss.android.ugc.aweme.main.MainActivity";
    private final WeakHashMap<Activity, Button> buttons = new WeakHashMap<>();
    private Activity resumed;

    @Override public void onActivityResumed(Activity activity) {
        String name = activity.getClass().getName();
        if (!SETTINGS.equals(name) && !MAIN.equals(name)) return;
        resumed = activity;
        activity.getWindow().getDecorView().post(() -> {
            if (resumed == activity && !activity.isFinishing() && !activity.isDestroyed()) {
                attach(activity, SETTINGS.equals(name));
            }
        });
    }

    private void attach(Activity activity, boolean settings) {
        if (buttons.containsKey(activity)) return;
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) content;
        AktUi ui = AktUi.withState(activity, new ModState(activity));
        String title = settings ? AktAssets.settingsTitle(activity) : "AKT";
        Button button = ui.button(title, true, () -> {
            if (settings) open(activity); else quick(activity);
        });
        if (!settings) {
            button.setContentDescription("Быстрые действия TikTok AKT");
            button.setOnLongClickListener(v -> {
                open(activity);
                return true;
            });
        }
        FrameLayout.LayoutParams placement = new FrameLayout.LayoutParams(-2, -2,
            Gravity.END | Gravity.TOP);
        placement.setMarginEnd(ui.dp(12));
        placement.topMargin = ui.dp(settings ? 58 : 78);
        WindowInsets insets = root.getRootWindowInsets();
        if (android.os.Build.VERSION.SDK_INT >= 28 && insets != null && insets.getDisplayCutout() != null) {
            placement.topMargin += insets.getDisplayCutout().getSafeInsetTop();
        }
        root.addView(button, placement);
        buttons.put(activity, button);
    }

    private void open(Activity activity) {
        activity.startActivity(new Intent(activity, ModActivity.class));
    }

    private void quick(Activity activity) {
        ModState state = new ModState(activity);
        AktUi ui = AktUi.withState(activity, state);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        for (String id : state.quick().split(",")) {
            switch (id) {
                case "profile":
                    labels.add("Профиль · " + state.profileSummary());
                    actions.add(() -> {
                        String[] profiles = state.profiles().toArray(new String[0]);
                        ui.alert().setTitle("Профили AKT").setItems(profiles, (dialog, index) -> {
                            state.update("active", profiles[index]);
                            detach(activity);
                            attach(activity, false);
                        }).setNegativeButton("Отмена", null).show();
                    });
                    break;
                case "clean":
                    labels.add("Чистый режим · только локальная проверка");
                    actions.add(() -> demo(activity));
                    break;
                case "speed":
                    labels.add("Скорость · только локальная проверка");
                    actions.add(() -> demo(activity));
                    break;
                case "segments":
                    labels.add("Пропуск сегментов · только локальная проверка");
                    actions.add(() -> demo(activity));
                    break;
                case "network":
                    labels.add("Сетевой индикатор · плеер TikTok вне области управления");
                    actions.add(() -> activity.startActivity(new Intent(activity, ModActivity.class).putExtra("feature", 115)));
                    break;
                default:
                    break;
            }
        }
        labels.add(AktAssets.settingsTitle(activity));
        actions.add(() -> open(activity));
        ui.alert().setTitle("Быстрые действия AKT").setItems(labels.toArray(new String[0]),
            (dialog, index) -> actions.get(index).run()).setNegativeButton("Закрыть", null).show();
    }

    private void demo(Activity activity) { activity.startActivity(new Intent(activity, DemoActivity.class)); }

    private void detach(Activity activity) {
        Button button = buttons.remove(activity);
        if (button != null && button.getParent() instanceof FrameLayout)
            ((FrameLayout) button.getParent()).removeView(button);
        if (resumed == activity) resumed = null;
    }

    @Override public void onActivityPaused(Activity activity) { detach(activity); }
    @Override public void onActivityDestroyed(Activity activity) { detach(activity); }
    @Override public void onActivityCreated(Activity activity, Bundle state) {}
    @Override public void onActivityStarted(Activity activity) {}
    @Override public void onActivityStopped(Activity activity) {}
    @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
}
