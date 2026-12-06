package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textview.MaterialTextView;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.QueryItemCmd;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.InputSVDialog;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavPopCallback;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;

/**
 * Tag multi-select for the items list's bulk tag actions: a checkbox list
 * of candidate tag strings whose checked set pops back as a
 * {@link Result}. Two modes:
 * <ul>
 * <li>add mode - candidates are EVERY distinct tag in the database, plus
 * an "add new tag" affordance that pushes the shared input dialog (new
 * strings land checked in the chosen set);</li>
 * <li>remove mode - candidates are the union of the tags carried by the
 * SELECTED items only (removing a tag the items do not carry would be a
 * silent no-op, so it is not offered).</li>
 * </ul>
 * Deduplication is binary-exact (the LinkedHashSet), matching the app-wide
 * tag semantics: "Milk" and "milk" are distinct tags.
 */
public class TagsMultiSelectPage extends StatefulView<Activity> implements RequireComponent<Provider>, View.OnClickListener, NavPopCallback<Activity> {

    private static final String TAG = TagsMultiSelectPage.class.getName();

    @NavInject
    private transient INavigator mNavigator;
    @NavInject
    private transient NavRoute mNavRoute;

    private transient ILogger mLogger;
    private transient Provider mSvProvider;
    private transient RxDisposer mRxDisposer;
    private transient QueryItemCmd mQueryItemCmd;

    private transient ScrollView mScrollTagCheckboxes;
    private transient LinearLayout mTagCheckboxContainer;
    private transient MaterialTextView mNoTagsText;
    /**
     * The "add new tag" affordance (add mode only). Created WITHOUT a
     * resource id (like ItemItemSV's popup rows), so identity is its only
     * marker - showCandidates' rebuild loop must spare it by reference or
     * it would delete itself on every candidate load.
     */
    private transient MaterialButton mAddNewTagButton;

    private final boolean mAddMode;
    /** The bulk selection the tags apply to (frozen route args). */
    private final List<Long> mItemIds;
    /** The chosen tag strings, binary-exact deduped in selection order. */
    private final LinkedHashSet<String> mChosenTags;

    public TagsMultiSelectPage(Args args) {
        mAddMode = args != null && args.isAddMode();
        mItemIds = args == null ? Collections.emptyList() : args.getItemIds();
        mChosenTags = new LinkedHashSet<>();
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mLogger = mSvProvider.get(ILogger.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mQueryItemCmd = mSvProvider.get(QueryItemCmd.class);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.page_tags_multi_select, container, false);
        mScrollTagCheckboxes = rootLayout.findViewById(R.id.scroll_tag_checkboxes);
        mTagCheckboxContainer = rootLayout.findViewById(R.id.container_tag_checkboxes);
        mNoTagsText = rootLayout.findViewById(R.id.text_no_tags);
        Button cancelButton = rootLayout.findViewById(R.id.button_cancel);
        cancelButton.setOnClickListener(this);
        Button okButton = rootLayout.findViewById(R.id.button_ok);
        okButton.setOnClickListener(this);
        if (mAddMode) {
            // the "add new tag" affordance exists only in add mode: the
            // remove candidates come from the selected items, so a brand-new
            // tag could never be among them
            mAddNewTagButton = new MaterialButton(rootLayout.getContext());
            mAddNewTagButton.setText(R.string.action_add_new_tag);
            mAddNewTagButton.setOnClickListener(this);
            mTagCheckboxContainer.addView(mAddNewTagButton);
        }
        reloadCandidates();
        return rootLayout;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        mScrollTagCheckboxes = null;
        mTagCheckboxContainer = null;
        mNoTagsText = null;
        mAddNewTagButton = null;
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
    }

    /**
     * Re-reads the candidate tags from the DAO: every distinct tag (add
     * mode) or the union over the selected items (remove mode), then
     * renders one checkbox per candidate - already-chosen tags (entered via
     * the input dialog) render checked.
     */
    private void reloadCandidates() {
        if (mAddMode) {
            mRxDisposer.add("reloadCandidates",
                    mQueryItemCmd.findDistinctTags()
                            .observeOn(AndroidSchedulers.mainThread())
                            .subscribe(this::showCandidates));
        } else {
            mRxDisposer.add("reloadCandidates",
                    mQueryItemCmd.findTagsByItemIds(mItemIds)
                            .observeOn(AndroidSchedulers.mainThread())
                            .subscribe(this::showCandidates));
        }
    }

    private void showCandidates(List<String> candidateTags) {
        if (mTagCheckboxContainer == null) {
            return;
        }
        // keep the "add new tag" button (add mode, spared by reference - it
        // has no resource id); the candidate checkboxes are rebuilt on every
        // reload - the candidate set is tiny, so a full rebuild beats
        // incremental patching
        for (int i = mTagCheckboxContainer.getChildCount() - 1; i >= 0; i--) {
            View child = mTagCheckboxContainer.getChildAt(i);
            if ((child.getId() == View.NO_ID && child != mAddNewTagButton)
                    || child instanceof MaterialCheckBox) {
                mTagCheckboxContainer.removeView(child);
            }
        }
        for (String candidateTag : candidateTags) {
            mTagCheckboxContainer.addView(createTagCheckbox(candidateTag));
        }
        if (mNoTagsText != null) {
            mNoTagsText.setVisibility(candidateTags.isEmpty()
                    ? View.VISIBLE : View.GONE);
        }
    }

    private MaterialCheckBox createTagCheckbox(String tag) {
        MaterialCheckBox checkBox = new MaterialCheckBox(mTagCheckboxContainer.getContext());
        checkBox.setText(tag);
        checkBox.setChecked(mChosenTags.contains(tag));
        checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                mChosenTags.add(tag);
            } else {
                mChosenTags.remove(tag);
            }
        });
        return checkBox;
    }

    /**
     * A tag entered in the shared input dialog lands checked in the chosen
     * set (binary-exact dedup): an existing candidate checkbox for it is
     * checked in place, a new one is appended checked.
     */
    private void addEnteredTag(String tag) {
        mChosenTags.add(tag);
        if (mTagCheckboxContainer == null) {
            return;
        }
        // an entered tag means the empty-state label no longer applies
        if (mNoTagsText != null) {
            mNoTagsText.setVisibility(View.GONE);
        }
        for (int i = 0; i < mTagCheckboxContainer.getChildCount(); i++) {
            View child = mTagCheckboxContainer.getChildAt(i);
            if (child instanceof MaterialCheckBox
                    && tag.equals(((MaterialCheckBox) child).getText().toString())) {
                ((MaterialCheckBox) child).setChecked(true);
                mScrollTagCheckboxes.scrollTo(0, child.getBottom());
                return;
            }
        }
        mTagCheckboxContainer.addView(createTagCheckbox(tag));
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_cancel) {
            mNavigator.pop();
        } else if (id == R.id.button_ok) {
            List<String> chosenTags = new ArrayList<>(mChosenTags);
            if (chosenTags.isEmpty()) {
                mLogger.i(TAG, view.getContext().getString(R.string.error_please_select_item));
            } else {
                mNavigator.pop(Result.with(chosenTags));
            }
        } else {
            // the "add new tag" button (no resource id - it is created in
            // code, like ItemItemSV's popup rows)
            mNavigator.push(Routes.COMMON_INPUT_DIALOG,
                    InputSVDialog.Args.newArgs(
                            mSvProvider.getContext().getString(R.string.action_add_new_tag),
                            mSvProvider.getContext().getString(R.string.form_tag),
                            null),
                    this);
        }
    }

    @Override
    public void onPop(INavigator navigator, NavRoute navRoute, Activity activity, View currentView) {
        InputSVDialog.Result result = InputSVDialog.Result.of(navRoute);
        if (result != null) {
            String text = result.getText();
            if (text != null && !text.trim().isEmpty()) {
                addEnteredTag(text.trim());
            }
        }
    }

    public static class Result implements Serializable {
        public static Result of(NavRoute navRoute) {
            if (navRoute != null) {
                Serializable result = navRoute.getRouteResult();
                if (result instanceof Result) {
                    return (Result) result;
                }
            }
            return null;
        }

        static Result with(List<String> tags) {
            Result result = new Result();
            result.tags = new ArrayList<>(tags);
            return result;
        }

        private ArrayList<String> tags;

        public List<String> getTags() {
            return tags;
        }
    }

    public static class Args implements Serializable {
        /**
         * Add mode: candidates are every distinct tag, plus the "add new
         * tag" affordance.
         */
        public static Args addTags(List<Long> itemIds) {
            Args args = new Args();
            args.addMode = true;
            args.itemIds = new ArrayList<>(itemIds);
            return args;
        }

        /**
         * Remove mode: candidates are the union of the tags carried by the
         * given items. A defensive copy is kept so a later caller-side
         * mutation cannot change what the page reads.
         */
        public static Args removeTags(List<Long> itemIds) {
            Args args = new Args();
            args.addMode = false;
            args.itemIds = new ArrayList<>(itemIds);
            return args;
        }

        public static Args of(Serializable args) {
            if (args instanceof Args) {
                return (Args) args;
            }
            return null;
        }

        private boolean addMode;
        private ArrayList<Long> itemIds;

        public boolean isAddMode() {
            return addMode;
        }

        public List<Long> getItemIds() {
            return itemIds;
        }
    }
}
