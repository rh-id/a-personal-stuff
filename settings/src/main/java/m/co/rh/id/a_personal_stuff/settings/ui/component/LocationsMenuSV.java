package m.co.rh.id.a_personal_stuff.settings.ui.component;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.settings.R;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;

/**
 * Settings entry into the location tree manager: pushes the location picker
 * page WITHOUT args, which opens it as the plain editor (add/rename/delete,
 * no result-on-tap pick row - the page's constructor tolerates null args for
 * exactly this manage mode). The route lives in :base and is registered by
 * the hosting app's navigator provider, so the shared INavigator resolves it
 * the same way every other cross-module route push does.
 */
public class LocationsMenuSV extends StatefulView<Activity> implements View.OnClickListener {

    @NavInject
    private transient INavigator mNavigator;

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View view = activity.getLayoutInflater().inflate(R.layout.menu_locations, container, false);
        Button button = view.findViewById(R.id.menu_locations);
        button.setOnClickListener(this);
        return view;
    }

    @Override
    public void onClick(View view) {
        int viewId = view.getId();
        if (viewId == R.id.menu_locations) {
            // null args = manage mode (no "No location" pick row, no result)
            mNavigator.push(Routes.ITEM_LOCATION_PICKER_PAGE);
        }
    }
}
