package m.co.rh.id.a_personal_stuff.base.ui.page.common;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;

import androidx.appcompat.widget.LinearLayoutCompat;

import com.google.android.material.textview.MaterialTextView;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;

import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulViewDialog;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;

public class SelectionPage extends StatefulViewDialog<Activity> {
    @NavInject
    private transient INavigator mNavigator;
    @NavInject
    private transient NavRoute mNavRoute;

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        LinearLayoutCompat.LayoutParams layoutParams = new LinearLayoutCompat.LayoutParams(
                LinearLayoutCompat.LayoutParams.MATCH_PARENT,
                LinearLayoutCompat.LayoutParams.MATCH_PARENT
        );
        LinearLayoutCompat rootLayout = new LinearLayoutCompat(activity);
        rootLayout.setOrientation(LinearLayoutCompat.VERTICAL);
        rootLayout.setLayoutParams(layoutParams);
        rootLayout.setMinimumHeight(400);
        rootLayout.setPadding(48,48,48,48);
        ScrollView scrollView = new ScrollView(activity);
        LinearLayoutCompat linearLayout = new LinearLayoutCompat(activity);
        linearLayout.setOrientation(LinearLayoutCompat.VERTICAL);
        linearLayout.setLayoutParams(layoutParams);
        scrollView.addView(linearLayout);
        rootLayout.addView(scrollView);
        Args args = getArgs();
        if (args != null) {
            if (args.selectionStringKey != null && !args.selectionStringKey.isEmpty()) {
                int size = args.selectionStringKey.size();
                float density = activity.getResources().getDisplayMetrics().density;
                for (int i = 0; i < size; i++) {
                    final Integer popResult = i;
                    MaterialTextView selectionRow = new MaterialTextView(activity);
                    selectionRow.setText(args.selectionStringKey.get(i));
                    // plain list row: comfortable touch target with an
                    // overflow-menu look (radio circle dropped)
                    selectionRow.setMinimumHeight((int) (48 * density));
                    selectionRow.setPadding((int) (24 * density), (int) (12 * density),
                            (int) (24 * density), (int) (12 * density));
                    selectionRow.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    selectionRow.setOnClickListener(view -> mNavigator.pop(popResult));
                    if (args.selectedIndex != null && args.selectedIndex == i) {
                        // pre-selection without a radio circle: bold marks
                        // the current choice (e.g. the active sort order)
                        selectionRow.setTypeface(selectionRow.getTypeface(), Typeface.BOLD);
                    }
                    linearLayout.addView(selectionRow);
                }
            }
        }
        return rootLayout;
    }

    private Args getArgs() {
        return Args.of(mNavRoute);
    }

    public static class Args implements Serializable {
        public static Args with(Integer selectedIndex, Collection<Integer> selectedStringKey) {
            Args args = new Args();
            args.selectedIndex = selectedIndex;
            args.selectionStringKey = new ArrayList<>(selectedStringKey);
            return args;
        }

        private static Args of(NavRoute navRoute) {
            if (navRoute != null) {
                Serializable serializable = navRoute.getRouteArgs();
                if (serializable instanceof Args) {
                    return (Args) serializable;
                }
            }
            return null;
        }

        private Integer selectedIndex;
        private ArrayList<Integer> selectionStringKey;
    }
}
