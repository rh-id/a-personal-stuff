package m.co.rh.id.a_personal_stuff.app.ui.component.item;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ListPopupWindow;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.os.ConfigurationCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.chip.Chip;

import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;

import co.rh.id.lib.rx3_utils.subject.SerialBehaviorSubject;
import co.rh.id.lib.rx3_utils.subject.SerialOptionalBehaviorSubject;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.schedulers.Schedulers;
import io.reactivex.rxjava3.subjects.BehaviorSubject;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.ui.page.ItemStockMovementsPage;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.provider.component.ItemFileHelper;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.ImageViewPage;
import m.co.rh.id.a_personal_stuff.base.util.UiUtils;
import m.co.rh.id.a_personal_stuff.item_checklist.provider.command.QueryItemChecklistCmd;
import m.co.rh.id.a_personal_stuff.item_checklist.provider.notifier.ItemChecklistChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_checklist.ui.page.ItemChecklistSelectPage;
import m.co.rh.id.a_personal_stuff.item_checklist.ui.page.ItemChecklistsPage;
import m.co.rh.id.a_personal_stuff.item_lending.provider.command.QueryItemLendingCmd;
import m.co.rh.id.a_personal_stuff.item_lending.provider.notifier.ItemLendingChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_lending.ui.page.ItemLendingsPage;
import m.co.rh.id.a_personal_stuff.item_maintenance.ui.page.ItemMaintenancesPage;
import m.co.rh.id.a_personal_stuff.item_purchase.entity.ItemPurchase;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.command.QueryItemPurchaseCmd;
import m.co.rh.id.a_personal_stuff.item_purchase.provider.notifier.ItemPurchaseChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_purchase.ui.page.ItemPurchasesPage;
import m.co.rh.id.a_personal_stuff.item_reminder.ui.page.ItemRemindersPage;
import m.co.rh.id.a_personal_stuff.item_usage.entity.ItemUsage;
import m.co.rh.id.a_personal_stuff.item_usage.provider.command.QueryItemUsageCmd;
import m.co.rh.id.a_personal_stuff.item_usage.provider.notifier.ItemUsageChangeNotifier;
import m.co.rh.id.a_personal_stuff.item_usage.ui.page.ItemUsagesPage;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.RouteOptions;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.aprovider.Provider;

public class ItemItemSV extends StatefulView<Activity> implements RequireComponent<Provider>, View.OnClickListener {

    private static final String TAG = ItemItemSV.class.getName();

    @NavInject
    private transient INavigator mNavigator;

    private transient Provider mSvProvider;
    private transient ILogger mLogger;
    private transient ExecutorService mExecutorService;
    private transient ItemFileHelper mItemFileHelper;
    private transient RxDisposer mRxDisposer;
    private transient QueryItemUsageCmd mQueryItemUsageCmd;
    private transient QueryItemPurchaseCmd mQueryItemPurchaseCmd;
    private transient QueryItemChecklistCmd mQueryItemChecklistCmd;
    private transient QueryItemLendingCmd mQueryItemLendingCmd;
    /**
     * The currently shown more-actions popup, if any. Kept so it can be
     * dismissed when this card's view tree detaches (BACK navigation) or when
     * this SV is disposed — the popup lives in its own window and would
     * otherwise stay floating above the resumed screen until an outside tap.
     * Transient: ListPopupWindow is not serializable and never survives a
     * state restore.
     */
    private transient ListPopupWindow mMoreActionPopup;

    private final SerialBehaviorSubject<ItemState> mItemState;
    private final SerialOptionalBehaviorSubject<Integer> mUsageCount;
    private final SerialOptionalBehaviorSubject<Integer> mChecklistCount;
    private final SerialOptionalBehaviorSubject<Integer> mLendingCount;
    private final DateFormat mDateFormat;
    private transient BehaviorSubject<Optional<ItemImage>> mItemImageDisplay;
    private transient int mDefaultExpiredDateColor;
    private transient BehaviorSubject<Integer> mExpiredDateColor;

    /**
     * Whether this row renders the compact appearance. Reactive so a mode
     * switch re-applies the matching {@link ConstraintSet} to the existing
     * view tree (no re-inflation, no RecyclerView recycling churn).
     */
    private final SerialBehaviorSubject<Boolean> mCompact;

    private transient OnItemEditClicked mOnItemEditClicked;
    private transient OnItemDeleteClicked mOnItemDeleteClicked;
    private transient OnItemDuplicateClicked mOnItemDuplicateClicked;
    private transient OnItemArchiveClicked mOnItemArchiveClicked;
    private transient OnItemLongClicked mOnItemLongClicked;
    /**
     * Whether this card is in bulk-selection mode: the checkbox shows, the
     * action buttons hide, and the whole card becomes the selection toggle
     * (the checked-id set is owned by the hosting ItemListSV — this flag
     * only drives the visuals and the click routing). Transient: the mode
     * is re-pushed into the rows after a process-death restore via
     * ItemRecyclerViewAdapter.setRowSelectionMode.
     */
    private transient boolean mSelectionMode;
    /**
     * Whether the bound item is currently checked (drives the selection
     * checkbox; meaningful only while {@link #mSelectionMode} is set, but
     * kept current regardless so entering the mode later renders the right
     * checkmark).
     */
    private transient boolean mSelected;
    /**
     * The hosting list's id→breadcrumb map for the location badge, handed
     * down via {@link #setLocationPaths(Map)} (ItemListSV → adapter → this,
     * like the other view data). Null until the first fetch lands - the
     * badge then falls back to the location's own name.
     */
    private transient Map<Long, String> mLocationPaths;

    public ItemItemSV() {
        this(false);
    }

    public ItemItemSV(boolean compact) {
        mItemState = new SerialBehaviorSubject<>();
        mCompact = new SerialBehaviorSubject<>();
        mCompact.onNext(compact);
        mUsageCount = new SerialOptionalBehaviorSubject<>();
        mChecklistCount = new SerialOptionalBehaviorSubject<>();
        mLendingCount = new SerialOptionalBehaviorSubject<>();
        mDateFormat = new SimpleDateFormat("dd MMM yyyy, HH:mm");
    }

    public void setCompact(boolean compact) {
        mCompact.onNext(compact);
    }

    /**
     * Hands the id→breadcrumb map down (ItemListSV → adapter → this) and
     * re-publishes the current item so already-bound rows re-render with the
     * fresh paths - the same re-publish trick the compact switch uses
     * (cheap: the subscribe block mostly does setText).
     */
    public void setLocationPaths(Map<Long, String> locationPaths) {
        mLocationPaths = locationPaths;
        ItemState current = mItemState.getValue();
        if (current != null) {
            mItemState.onNext(current);
        }
    }

    public boolean isCompact() {
        Boolean value = mCompact.getValue();
        return value != null && value;
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mLogger = mSvProvider.get(ILogger.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        mItemFileHelper = mSvProvider.get(ItemFileHelper.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        mQueryItemUsageCmd = mSvProvider.get(QueryItemUsageCmd.class);
        mQueryItemPurchaseCmd = mSvProvider.get(QueryItemPurchaseCmd.class);
        mQueryItemChecklistCmd = mSvProvider.get(QueryItemChecklistCmd.class);
        mQueryItemLendingCmd = mSvProvider.get(QueryItemLendingCmd.class);
        mItemImageDisplay = BehaviorSubject.create();
        mDefaultExpiredDateColor = ContextCompat.getColor(provider.getContext(), m.co.rh.id.a_personal_stuff.base.R.color.light_green_600);
        mExpiredDateColor = BehaviorSubject.createDefault(mDefaultExpiredDateColor);
    }

    @Override
    protected View createView(Activity activity, ViewGroup container) {
        // Single unified layout; compact vs detailed is a ConstraintSet applied
        // to this same view tree (see createView_onCompactChanged), not a
        // different inflation. All views below always exist.
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.item_item, container, false);
        rootLayout.setOnClickListener(this);
        // Bulk-selection mode: the WHOLE card is the touch target (the
        // checkbox itself is non-clickable, see item_item.xml), so the
        // long-press lives on the root and just reports upward — the
        // hosting list decides whether a long-press means anything
        // (it toggles only while selection is already active).
        rootLayout.setOnLongClickListener(view -> {
            if (mOnItemLongClicked != null) {
                mOnItemLongClicked.itemItemSv_onItemLongClicked(mItemState.getValue());
                return true;
            }
            return false;
        });
        MaterialCheckBox checkboxSelect = rootLayout.findViewById(R.id.checkbox_select);
        // ConstraintSet operates on the ConstraintLayout child, not the CardView root.
        ConstraintLayout constraintRoot =
                rootLayout.findViewById(R.id.constraint_root);
        ImageView imageViewThumbnail = rootLayout.findViewById(R.id.imageView_thumbnail);
        imageViewThumbnail.setOnClickListener(this);
        TextView expireDateTimeText = rootLayout.findViewById(R.id.text_expired_date_time);
        TextView nameText = rootLayout.findViewById(R.id.text_name);
        TextView amountText = rootLayout.findViewById(R.id.text_amount);
        TextView priceText = rootLayout.findViewById(R.id.text_price);
        TextView barcodeText = rootLayout.findViewById(R.id.text_barcode);
        Button editButton = rootLayout.findViewById(R.id.button_edit);
        editButton.setOnClickListener(this);
        MaterialButton archiveButton = rootLayout.findViewById(R.id.button_archive);
        archiveButton.setOnClickListener(this);
        Button deleteButton = rootLayout.findViewById(R.id.button_delete);
        deleteButton.setOnClickListener(this);
        Button moreActionButton = rootLayout.findViewById(R.id.button_more_action);
        moreActionButton.setOnClickListener(this);
        // The overflow popup opens in its own window, so it outlives this card's
        // view tree: if BACK (or any navigation) detaches the page while it is
        // open, it keeps floating above the resumed screen until an outside tap
        // (orphaned-popup defect). Dismiss it when this card detaches;
        // dispose() covers the teardown path where no detach happens first.
        rootLayout.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                // nothing to do
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                dismissMoreActionPopup();
            }
        });
        Button usageCountButton = rootLayout.findViewById(R.id.button_usage_count);
        usageCountButton.setOnClickListener(this);
        Button checklistCountButton = rootLayout.findViewById(R.id.button_checklist_count);
        checklistCountButton.setOnClickListener(this);
        Button lendingCountButton = rootLayout.findViewById(R.id.button_lending_count);
        lendingCountButton.setOnClickListener(this);
        ViewGroup tagDisplayContainer = rootLayout.findViewById(R.id.container_tag_display);
        // Chip-styled wrapping TextView (see item_item.xml), NOT a Material
        // Chip: Material Chips are single-line by design and would ellipsize
        // long location breadcrumbs mid-path. Still a direct child of the
        // ConstraintLayout under the same id, so the compact ConstraintSet
        // keeps hiding it by id and both layout constraints stay intact.
        TextView locationDisplayText =
                rootLayout.findViewById(R.id.container_location_display);

        // Apply the matching constraints whenever the mode changes (and once on
        // bind, since the subject replays its current value to new subscribers).
        ConstraintSet compactSet = new ConstraintSet();
        compactSet.load(activity, R.xml.item_item_compact_constraints);
        // Clone the detailed constraints straight from the inflated
        // ConstraintLayout child (the layout root is a CardView, so loading the
        // detailed set from the layout resource would be ambiguous; cloning the
        // live view's constraints is unambiguous).
        ConstraintSet detailedSet = new ConstraintSet();
        detailedSet.clone(constraintRoot);
        // Bulk-selection variant of the detailed set: the checkbox becomes
        // visible at the card's start and every content row that normally
        // anchors to the card's start is re-anchored to the checkbox's END, so
        // thumbnail-less rows never draw the checkbox OVER the name/badge/tag
        // chips (Phase D finding). A padding-based indent cannot do this — the
        // checkbox lives inside the padded root, so it would shift WITH the
        // content and still overlap. applyTo (not padding) also reliably
        // re-runs ConstraintLayout's solver on already-laid-out rows. The
        // thumbnail keeps its full-width overlay: the checkbox sits on its
        // corner (standard selection UI), and the count badges stay
        // end-anchored. The XML 16dp start margin (text_margin) is what
        // keeps a breathing gap after the checkbox — but connect() RESETS
        // the margins of the anchors it touches (the END connect resets the
        // end margin too), so every view's original margins are captured
        // BEFORE re-anchoring and explicitly re-applied on the selection
        // set right after.
        ConstraintSet detailedSelectionSet = new ConstraintSet();
        detailedSelectionSet.clone(detailedSet);
        detailedSelectionSet.setVisibility(R.id.checkbox_select, View.VISIBLE);
        int[] shiftedViews = {R.id.text_expired_date_time, R.id.text_name,
                R.id.text_amount, R.id.text_price, R.id.text_barcode,
                R.id.container_tag_display, R.id.container_location_display};
        for (int shiftedViewId : shiftedViews) {
            View shiftedView = constraintRoot.findViewById(shiftedViewId);
            ViewGroup.MarginLayoutParams shiftedLp =
                    (ViewGroup.MarginLayoutParams) shiftedView.getLayoutParams();
            int startMargin = shiftedLp.getMarginStart();
            int endMargin = shiftedLp.getMarginEnd();
            detailedSelectionSet.connect(shiftedViewId, ConstraintSet.START,
                    R.id.checkbox_select, ConstraintSet.END);
            // the match_parent text rows must become match-constrained so the
            // re-anchored start actually shrinks their width instead of
            // overflowing past the card edge
            detailedSelectionSet.constrainWidth(shiftedViewId,
                    ConstraintSet.MATCH_CONSTRAINT);
            detailedSelectionSet.connect(shiftedViewId, ConstraintSet.END,
                    ConstraintSet.PARENT_ID, ConstraintSet.END);
            // re-apply the XML margins the connects above wiped: the 16dp
            // text_margin keeps the gap after the checkbox, the end margin
            // keeps the distance from the card edge
            detailedSelectionSet.setMargin(shiftedViewId, ConstraintSet.START,
                    startMargin);
            detailedSelectionSet.setMargin(shiftedViewId, ConstraintSet.END,
                    endMargin);
        }
        // In normal mode the 48dp action-button row under the pill forms the
        // card's bottom band; in selection mode that row is fully GONE, so
        // the pill (now the bottom-most element) lands flush on the card's
        // inner bottom edge. Anchor the pill's bottom to the parent with the
        // same 16dp rhythm the rows above it use, restoring the bottom
        // breathing room. Location-less cards hide the pill entirely; the
        // collapsed anchor's margins nudge their bottom spacing by ~3dp and
        // leave the layout otherwise unchanged.
        detailedSelectionSet.connect(R.id.container_location_display,
                ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID,
                ConstraintSet.BOTTOM, activity.getResources().getDimensionPixelSize(
                        m.co.rh.id.a_personal_stuff.base.R.dimen.text_margin));
        mRxDisposer.add("createView_onCompactChanged",
                mCompact.getSubject()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(compact -> {
                            ConstraintSet set = compact ? compactSet
                                    : (mSelectionMode ? detailedSelectionSet : detailedSet);
                            set.applyTo(constraintRoot);
                            // button_edit/button_delete/button_archive live nested inside
                            // the action container, so ConstraintSet (which targets direct
                            // children) can't reliably change their visibility — do it
                            // here: hidden in compact mode AND in selection mode; in
                            // detailed normal mode they show.
                            int secondaryVisibility = (compact || mSelectionMode)
                                    ? View.GONE : View.VISIBLE;
                            editButton.setVisibility(secondaryVisibility);
                            deleteButton.setVisibility(secondaryVisibility);
                            archiveButton.setVisibility(secondaryVisibility);
                            // The applied set snapshots the XML visibility, so any
                            // code-set visibility must be re-asserted after every
                            // applyTo — including the selection-mode override of the
                            // overflow button. In normal mode the archived rule in
                            // the item-state subscription owns it (corrected by the
                            // re-publish this block triggers at its end).
                            if (mSelectionMode) {
                                moreActionButton.setVisibility(View.GONE);
                            }
                            // Re-publish the current item so data-driven visibility
                            // (e.g. thumbnail hidden when there's no image, description
                            // hidden when empty, detailed-only fields in detailed mode)
                            // is re-applied after applyTo resets views from the set's
                            // snapshot. Cheap: the subscribe block mostly does setText,
                            // and its detailed-field mutations are gated on !isCompact().
                            ItemState current = mItemState.getValue();
                            if (current != null) {
                                mItemState.onNext(current);
                            }
                        }));

        mRxDisposer.add("createView_onExpiredDateColorChanged",
                mExpiredDateColor.observeOn(AndroidSchedulers.mainThread())
                        .subscribe(expireDateTimeText::setBackgroundColor)
        );
        mRxDisposer.add("createView_onImageThumbnailFileChanged",
                mItemImageDisplay
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemImage -> {
                            if (itemImage.isPresent()) {
                                String fileName = itemImage.get().fileName;
                                File file = mItemFileHelper.getItemImageThumbnail(fileName);
                                imageViewThumbnail.setImageURI(Uri.fromFile(file));
                                imageViewThumbnail.setVisibility(View.VISIBLE);
                                Uri actualImageUri = Uri.fromFile(mItemFileHelper.getItemImage(fileName));
                                imageViewThumbnail.setTransitionName(actualImageUri.toString());
                            } else {
                                imageViewThumbnail.setVisibility(View.GONE);
                                imageViewThumbnail.setTransitionName(null);
                            }
                        })
        );
        mRxDisposer.add("createView_onItemStateChanged",
                mItemState.getSubject()
                        .doOnNext(itemState -> {
                            List<ItemImage> itemImages = itemState.getItemImages();
                            if (!itemImages.isEmpty()) {
                                ItemImage itemImage = itemImages.get(itemImages.size() - 1);
                                mItemImageDisplay.onNext(Optional.of(itemImage));
                            } else {
                                mItemImageDisplay.onNext(Optional.empty());
                            }
                            Date expiredDateTime = itemState.getItemExpiredDateTime();
                            if (expiredDateTime != null) {
                                Instant expiredInstant = expiredDateTime.toInstant();
                                Instant now = Instant.now();
                                Duration difference = Duration.between(now, expiredInstant);
                                long days = difference.toDays();
                                int colorInt = Color.RED;
                                if (days > 1) {
                                    if (days > 14) {
                                        days = 14;
                                    }
                                    float ratio = (255 * ((float) days / 14));
                                    int red = (int) (255 - ratio);
                                    int green = Color.green(mDefaultExpiredDateColor);
                                    int blue = Color.blue(mDefaultExpiredDateColor);
                                    colorInt = Color.rgb(red, green, blue);
                                }
                                mExpiredDateColor.onNext(colorInt);
                            }
                        })
                        .subscribeOn(Schedulers.from(mExecutorService))
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemState -> {
                            nameText.setText(itemState.getItemName());
                            amountText.setText(activity.getString(R.string.amount_, itemState.getItemAmount()));
                            Date expiredDateTime = itemState.getItemExpiredDateTime();
                            // Only manage detailed-only field visibility in detailed
                            // mode; in compact mode the ConstraintSet hides them and
                            // we must not re-show them here.
                            if (!isCompact()) {
                                if (expiredDateTime != null) {
                                    Context context = expireDateTimeText.getContext();
                                    Date currentDate = new Date();
                                    if (currentDate.after(expiredDateTime)) {
                                        expireDateTimeText.setText(context.getString(R.string.expired_, mDateFormat.format(expiredDateTime)));
                                    } else {
                                        String expiredIn;
                                        Instant currentInstant = currentDate.toInstant();
                                        Instant expiredInstant = expiredDateTime.toInstant();
                                        Duration duration = Duration.between(currentInstant, expiredInstant);
                                        long days = duration.toDays();
                                        long hours = duration.toHours();
                                        long min = duration.toMinutes();
                                        if (days != 0) {
                                            expiredIn = context.getString(R.string._days, days);
                                        } else if (hours != 0) {
                                            expiredIn = context.getString(R.string._hours, hours);
                                        } else {
                                            expiredIn = context.getString(R.string._minutes, min);
                                        }
                                        expireDateTimeText.setText(context
                                                .getString(R.string.expired_in_, expiredIn));
                                    }
                                    expireDateTimeText.setVisibility(View.VISIBLE);
                                } else {
                                    expireDateTimeText.setText(null);
                                    expireDateTimeText.setVisibility(View.GONE);
                                }
                                BigDecimal price = itemState.getItemPrice();
                                if (price != null) {
                                    Locale locale = ConfigurationCompat.getLocales(activity.getResources().getConfiguration()).get(0);
                                    priceText.setText(activity.getString(R.string.price_, NumberFormat.getInstance(locale)
                                            .format(price)));
                                    priceText.setVisibility(View.VISIBLE);
                                } else {
                                    priceText.setText(null);
                                    priceText.setVisibility(View.GONE);
                                }
                                String barcode = itemState.getItemBarcode();
                                if (barcode != null && !barcode.isEmpty()) {
                                    barcodeText.setText(activity.getString(R.string.barcode_, barcode));
                                    barcodeText.setVisibility(View.VISIBLE);
                                } else {
                                    barcodeText.setVisibility(View.GONE);
                                }
                                Collection<ItemTag> itemTags = itemState.getItemTags();
                                tagDisplayContainer.removeAllViews();
                                if (!itemTags.isEmpty()) {
                                    for (ItemTag itemTag : itemTags) {
                                        Chip chip = new Chip(activity);
                                        chip.setText(itemTag.tag);
                                        tagDisplayContainer.addView(chip);
                                    }
                                }
                                // Tags and location live in separate dedicated rows
                                // (product decision: keeps tags visually separate from
                                // the location and gives long breadcrumbs the full row
                                // width instead of sharing one wrapped chip line), so
                                // their visibility is two independent decisions: tag
                                // row iff the item has tags, location row iff the item
                                // has a location. Both rows are detailed-only: the
                                // compact ConstraintSet hides them, and the re-publish
                                // after ConstraintSet.applyTo (see
                                // createView_onCompactChanged) re-applies this
                                // data-driven visibility on every mode switch, so a
                                // previously-shown row cannot leak into compact cards.
                                if (itemTags.isEmpty()) {
                                    tagDisplayContainer.setVisibility(View.GONE);
                                } else {
                                    tagDisplayContainer.setVisibility(View.VISIBLE);
                                }
                                ItemLocation itemLocation = itemState.getItemLocation();
                                if (itemLocation != null) {
                                    // Chip-styled wrapping TextView instead of a
                                    // Material Chip (user decision): Material Chips
                                    // are single-line by design and ellipsize long
                                    // breadcrumbs ("...L1…"); this label must wrap
                                    // to additional lines. Pill background, place
                                    // icon and body text scale live in
                                    // item_item.xml + bg_location_chip.xml; here we
                                    // only bind text, tint and visibility. The path
                                    // comes from the list-scoped id→breadcrumb map;
                                    // until that map has loaded (or when it is
                                    // missing the entry) the location's own name
                                    // is the fallback.
                                    String locationPath = mLocationPaths == null
                                            ? null : mLocationPaths.get(itemLocation.id);
                                    locationDisplayText.setText(locationPath != null
                                            ? locationPath : itemLocation.name);
                                    // day/night-aware icon tint (the drawable
                                    // itself is untinted). TextView
                                    // .setCompoundDrawableTintList is API 23+ and
                                    // minSdk is 21, so the icon is tinted directly:
                                    // mutate() so other cards' shared constant state
                                    // is untouched, wrap() so the tint applies on
                                    // all supported APIs.
                                    Drawable placeIcon = ContextCompat.getDrawable(
                                            activity, R.drawable.ic_place_black).mutate();
                                    placeIcon = DrawableCompat.wrap(placeIcon);
                                    DrawableCompat.setTintList(placeIcon,
                                            ContextCompat.getColorStateList(
                                                    activity,
                                                    m.co.rh.id.a_personal_stuff.base.R.color.daynight_black_white));
                                    locationDisplayText
                                            .setCompoundDrawablesRelativeWithIntrinsicBounds(
                                                    placeIcon, null, null, null);
                                    locationDisplayText.setVisibility(View.VISIBLE);
                                } else {
                                    locationDisplayText.setVisibility(View.GONE);
                                }
                            }
                            // Archive state drives the archive button's icon (archive
                            // vs unarchive) and hides the overflow menu while archived
                            // (delete stays reachable through the archive page's card).
                            // Applied on EVERY emission, unconditionally: both writes
                            // are idempotent (View.setVisibility no-ops when unchanged),
                            // so re-publishing the same state (e.g. the compact-mode
                            // switch re-publishing after applyTo) is cheap and the views
                            // self-heal after any reset.
                            boolean archived = itemState.isArchived();
                            // the icons live in :base (same package-R rule as
                            // the base color/transition references in this file)
                            archiveButton.setIconResource(archived
                                    ? m.co.rh.id.a_personal_stuff.base.R.drawable.ic_unarchive_black
                                    : m.co.rh.id.a_personal_stuff.base.R.drawable.ic_archive_black);
                            // Bulk-selection chrome, re-asserted on EVERY emission the
                            // same way: ConstraintSet.applyTo resets views from the
                            // XML-visibility snapshot, and setSelectionMode's /
                            // setSelected's re-publish relies on this block applying
                            // the mode in one shot. edit/delete/archive are GONE in
                            // compact mode OR selection mode (the compact block owns
                            // the transient write right after applyTo; this re-assert
                            // is what makes a mode flip stick without a rebind).
                            // Normal mode writes the compact rule only, leaving the
                            // archived-only overflow rule above intact.
                            moreActionButton.setVisibility((mSelectionMode || archived)
                                    ? View.GONE : View.VISIBLE);
                            int secondaryVisibility = (mSelectionMode || isCompact())
                                    ? View.GONE : View.VISIBLE;
                            editButton.setVisibility(secondaryVisibility);
                            deleteButton.setVisibility(secondaryVisibility);
                            archiveButton.setVisibility(secondaryVisibility);
                            checkboxSelect.setVisibility(mSelectionMode
                                    ? View.VISIBLE : View.GONE);
                            checkboxSelect.setChecked(mSelected);
                        }));
        mRxDisposer.add("createView_onItemStateChanged_updateUsageCount",
                mItemState.getSubject().observeOn(Schedulers.from(mExecutorService))
                        .subscribe(this::recomputeRemaining));
        // Live-refresh the badge when a purchase is added/updated/deleted from
        // another page — purchases don't mutate ItemState, so the item-state
        // subscription above would not fire on its own.
        mRxDisposer.add("createView_onPurchaseChanged_updateUsageCount",
                mSvProvider.get(ItemPurchaseChangeNotifier.class).getAnyItemPurchaseChangeFlow()
                        .observeOn(Schedulers.from(mExecutorService))
                        .filter(itemId -> itemId != null
                                && itemId.equals(getCurrentItemId()))
                        .subscribe(itemId -> {
                            ItemState itemState = mItemState.getValue();
                            if (itemState != null) {
                                recomputeRemaining(itemState);
                            }
                        }));
        // Also live-refresh on usage changes for parity (the original badge
        // only re-ran on item-state changes, so it didn't refresh when a usage
        // was logged from the usages page).
        mRxDisposer.add("createView_onUsageChanged_updateUsageCount",
                mSvProvider.get(ItemUsageChangeNotifier.class).getAnyItemUsageChangeFlow()
                        .observeOn(Schedulers.from(mExecutorService))
                        .filter(itemId -> itemId != null
                                && itemId.equals(getCurrentItemId()))
                        .subscribe(itemId -> {
                            ItemState itemState = mItemState.getValue();
                            if (itemState != null) {
                                recomputeRemaining(itemState);
                            }
                        }));
        // Checklist count subscriptions
        mRxDisposer.add("createView_onItemStateChanged_updateChecklistCount",
                mItemState.getSubject().observeOn(Schedulers.from(mExecutorService))
                        .subscribe(this::recomputeChecklistCount));
        // Checklist-level events must also trigger recompute because bulk item-add
        // and checklist-delete only emit checklist-level events.
        mRxDisposer.add("createView_onChecklistChanged_updateChecklistCount",
                mSvProvider.get(ItemChecklistChangeNotifier.class).getAnyItemChecklistChangeFlow()
                        .observeOn(Schedulers.from(mExecutorService))
                        .subscribe(ignored -> {
                            ItemState itemState = mItemState.getValue();
                            if (itemState != null) {
                                recomputeChecklistCount(itemState);
                            }
                        }));
        mRxDisposer.add("createView_onChecklistItemChanged_updateChecklistCount",
                mSvProvider.get(ItemChecklistChangeNotifier.class).getAnyItemChecklistItemChangeFlow()
                        .observeOn(Schedulers.from(mExecutorService))
                        .subscribe(ignored -> {
                            ItemState itemState = mItemState.getValue();
                            if (itemState != null) {
                                recomputeChecklistCount(itemState);
                            }
                        }));
        // Lending count subscriptions: the badge shows the number of currently
        // open (unreturned) lendings. Lending events carry the affected item
        // id, so filter to this card's item (same shape as the purchase/usage
        // live-refresh subscriptions).
        mRxDisposer.add("createView_onItemStateChanged_updateLendingCount",
                mItemState.getSubject().observeOn(Schedulers.from(mExecutorService))
                        .subscribe(this::recomputeLentCount));
        mRxDisposer.add("createView_onLendingChanged_updateLendingCount",
                mSvProvider.get(ItemLendingChangeNotifier.class).getAnyItemLendingChangeFlow()
                        .observeOn(Schedulers.from(mExecutorService))
                        .filter(itemId -> itemId != null
                                && itemId.equals(getCurrentItemId()))
                        .subscribe(itemId -> {
                            ItemState itemState = mItemState.getValue();
                            if (itemState != null) {
                                recomputeLentCount(itemState);
                            }
                        }));
        mRxDisposer.add("createView_onUsageCountChanged", mUsageCount.getSubject()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(optLong -> {
                    // Usage button is a detailed-only element; compact mode hides
                    // it via the ConstraintSet, so only show it in detailed mode.
                    if (optLong.isPresent() && !isCompact()) {
                        usageCountButton.setText(optLong.get().toString());
                        usageCountButton.setVisibility(View.VISIBLE);
                    } else {
                        usageCountButton.setVisibility(View.GONE);
                    }
                }));
        mRxDisposer.add("createView_onChecklistCountChanged", mChecklistCount.getSubject()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(optCount -> {
                    // Checklist button is detailed-only, like the usage button;
                    // compact mode hides it via the ConstraintSet.
                    if (optCount.isPresent() && !isCompact()) {
                        checklistCountButton.setText(optCount.get().toString());
                        checklistCountButton.setVisibility(View.VISIBLE);
                    } else {
                        checklistCountButton.setVisibility(View.GONE);
                    }
                }));
        mRxDisposer.add("createView_onLendingCountChanged", mLendingCount.getSubject()
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(optCount -> {
                    // Lending button is detailed-only, like the usage button;
                    // compact mode hides it via the ConstraintSet.
                    if (optCount.isPresent() && !isCompact()) {
                        lendingCountButton.setText(optCount.get().toString());
                        lendingCountButton.setVisibility(View.VISIBLE);
                    } else {
                        lendingCountButton.setVisibility(View.GONE);
                    }
                }));
        return rootLayout;
    }

    @Override
    public void dispose(Activity activity) {
        super.dispose(activity);
        dismissMoreActionPopup();
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
    }

    /**
     * Recompute the "remaining" badge as {@code itemAmount − Σusage + Σpurchase}.
     * Both usage and purchase are pure logs that don't touch Item.amount, so the
     * remaining quantity is derived here. The badge is shown whenever there is
     * at least one usage or purchase log; otherwise it is hidden (null).
     */
    private void recomputeRemaining(ItemState itemState) {
        long itemId = itemState.getItemId();
        List<ItemUsage> itemUsages = mQueryItemUsageCmd.findItemUsageByItemId(itemId).blockingGet();
        List<ItemPurchase> itemPurchases = mQueryItemPurchaseCmd.findItemPurchaseByItemId(itemId).blockingGet();
        boolean hasUsages = itemUsages != null && !itemUsages.isEmpty();
        boolean hasPurchases = itemPurchases != null && !itemPurchases.isEmpty();
        if (hasUsages || hasPurchases) {
            int count = itemState.getItemAmount();
            if (hasUsages) {
                for (ItemUsage itemUsage : itemUsages) {
                    count -= itemUsage.amount;
                }
            }
            if (hasPurchases) {
                for (ItemPurchase itemPurchase : itemPurchases) {
                    count += itemPurchase.amount;
                }
            }
            mUsageCount.onNext(count);
        } else {
            mUsageCount.onNext(null);
        }
    }

    /**
     * Recompute the checklist badge as the number of checklists that
     * contain this item; hidden when the item is in no checklist (null).
     */
    private void recomputeChecklistCount(ItemState itemState) {
        int count = mQueryItemChecklistCmd.countChecklistsByItemId(itemState.getItemId()).blockingGet();
        mChecklistCount.onNext(count > 0 ? count : null);
    }

    /**
     * Recompute the lending badge as the number of currently open (unreturned)
     * lendings of this item; hidden when nothing is out (null).
     */
    private void recomputeLentCount(ItemState itemState) {
        int count = mQueryItemLendingCmd.countOpenLendingsByItemId(itemState.getItemId()).blockingGet();
        mLendingCount.onNext(count > 0 ? count : null);
    }

    private Long getCurrentItemId() {
        ItemState itemState = mItemState.getValue();
        return itemState == null ? null : itemState.getItemId();
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (mSelectionMode && id != R.id.card_root && id != R.id.button_edit) {
            // selection mode: the whole card is the selection toggle (routed
            // through the card_root branch below); the thumbnail and the
            // count badges stay technically clickable, so their push paths
            // are no-oped here (the action buttons are hidden anyway)
            return;
        }
        if (id == R.id.card_root || id == R.id.button_edit) {
            if (mOnItemEditClicked != null) {
                mOnItemEditClicked.itemItemSv_onItemEditClicked(mItemState.getValue());
            }
        } else if (id == R.id.imageView_thumbnail) {
            // Pass the item's full image list so the viewer can page through
            // every image, not just the single thumbnail shown in the row.
            // The currently-displayed thumbnail is the last image in the list
            // (see createView_onItemStateChanged), so start there.
            List<ItemImage> itemImages = mItemState.getValue().getItemImages();
            ArrayList<File> imageFiles = new ArrayList<>();
            for (ItemImage itemImage : itemImages) {
                imageFiles.add(mItemFileHelper.getItemImage(itemImage.fileName));
            }
            if (!imageFiles.isEmpty()) {
                int startIndex = imageFiles.size() - 1;
                mNavigator.push(Routes.COMMON_IMAGEVIEW,
                        ImageViewPage.Args.withFiles(imageFiles, startIndex)
                        , null,
                        RouteOptions.withTransition(m.co.rh.id.a_personal_stuff.base.R.transition.page_imageview_enter,
                                m.co.rh.id.a_personal_stuff.base.R.transition.page_imageview_exit)
                );
            }
        } else if (id == R.id.button_delete) {
            if (mOnItemDeleteClicked != null) {
                mOnItemDeleteClicked.itemItemSv_onItemDeleteClicked(mItemState.getValue());
            }
        } else if (id == R.id.button_archive) {
            if (mOnItemArchiveClicked != null) {
                mOnItemArchiveClicked.itemItemSv_onItemArchiveClicked(mItemState.getValue());
            }
        } else if (id == R.id.button_more_action) {
            showMoreActionList(view);
        } else if (id == R.id.button_usage_count) {
            // The badge reflects amount − Σusage + Σpurchase, so tapping it opens
            // the combined Stock Movements view that explains the number, rather
            // than the usages list alone.
            Long itemId = mItemState.getValue().getItemId();
            mNavigator.push(Routes.ITEM_STOCK_MOVEMENTS_PAGE,
                    ItemStockMovementsPage.Args.with(itemId));
        } else if (id == R.id.button_checklist_count) {
            ItemState itemState = mItemState.getValue();
            if (itemState != null && itemState.getItemId() != null) {
                mNavigator.push(Routes.ITEM_CHECKLISTS_PAGE,
                        ItemChecklistsPage.Args.with(itemState.getItemId(), itemState.getItemName()));
            }
        } else if (id == R.id.button_lending_count) {
            ItemState itemState = mItemState.getValue();
            if (itemState != null && itemState.getItemId() != null) {
                mNavigator.push(Routes.ITEM_LENDINGS_PAGE,
                        ItemLendingsPage.Args.with(itemState.getItemId()));
            }
        }
    }

    private void showMoreActionList(View anchor) {
        if (mSelectionMode) {
            // selection mode hides the overflow button; this guard keeps a
            // stale click event from opening the popup anyway
            return;
        }
        Context context = anchor.getContext();
        // "Open in Open Food Facts" only makes sense when the item has a
        // barcode, so that row is added conditionally (see below).
        ItemState itemState = mItemState.getValue();
        boolean hasBarcode = itemState != null
                && itemState.getItemBarcode() != null
                && !itemState.getItemBarcode().trim().isEmpty();
        List<Object> itemsList = new ArrayList<>();
        itemsList.add(context.getString(R.string.title_stock_movements));
        itemsList.add(context.getString(m.co.rh.id.a_personal_stuff.item_usage.R.string.title_usages));
        itemsList.add(context.getString(m.co.rh.id.a_personal_stuff.item_purchase.R.string.title_purchases));
        itemsList.add(context.getString(m.co.rh.id.a_personal_stuff.item_maintenance.R.string.title_maintenances));
        itemsList.add(context.getString(m.co.rh.id.a_personal_stuff.item_reminder.R.string.title_reminders));
        itemsList.add(context.getString(m.co.rh.id.a_personal_stuff.item_lending.R.string.title_lendings));
        itemsList.add(DIVIDER);
        itemsList.add(context.getString(m.co.rh.id.a_personal_stuff.item_checklist.R.string.title_add_to_checklist));
        itemsList.add(context.getString(R.string.title_duplicate));
        if (hasBarcode) {
            // LOCKSTEP: these rows map positionally onto the actionIdsList
            // below — the two lists must stay in identical order or clicks
            // silently misroute (MoreActionAdapter.actionIndexForPosition).
            itemsList.add(context.getString(R.string.open_in_open_food_facts));
            itemsList.add(context.getString(R.string.open_in_open_beauty_facts));
            itemsList.add(context.getString(R.string.open_in_open_products_facts));
            itemsList.add(context.getString(R.string.open_in_open_pet_facts));
        }
        itemsList.add(DIVIDER);
        itemsList.add(context.getString(R.string.title_archive));
        itemsList.add(context.getString(R.string.title_delete));
        List<Integer> actionIdsList = new ArrayList<>();
        actionIdsList.add(R.id.menu_item_stock_movements);
        actionIdsList.add(R.id.menu_item_usage_list);
        actionIdsList.add(R.id.menu_item_purchase_list);
        actionIdsList.add(R.id.menu_item_maintenance_list);
        actionIdsList.add(R.id.menu_item_reminder_list);
        actionIdsList.add(R.id.menu_item_lending_list);
        actionIdsList.add(R.id.menu_item_add_to_checklist);
        actionIdsList.add(R.id.menu_item_duplicate);
        if (hasBarcode) {
            // LOCKSTEP with the labels list above — identical order required.
            actionIdsList.add(R.id.menu_item_open_off);
            actionIdsList.add(R.id.menu_item_open_obf);
            actionIdsList.add(R.id.menu_item_open_products_facts);
            actionIdsList.add(R.id.menu_item_open_pet_facts);
        }
        actionIdsList.add(R.id.menu_item_archive);
        actionIdsList.add(R.id.menu_item_delete);
        Object[] items = itemsList.toArray(new Object[0]);
        int[] actionIds = new int[actionIdsList.size()];
        for (int i = 0; i < actionIdsList.size(); i++) {
            actionIds[i] = actionIdsList.get(i);
        }
        ListPopupWindow listPopupWindow = new ListPopupWindow(context);
        MoreActionAdapter adapter = new MoreActionAdapter(context, items);
        listPopupWindow.setAdapter(adapter);
        listPopupWindow.setAnchorView(anchor);
        // Drop down below the anchor, start-aligned — matches the old PopupMenu.
        listPopupWindow.setDropDownGravity(android.view.Gravity.START | android.view.Gravity.TOP);
        listPopupWindow.setHeight(ListPopupWindow.WRAP_CONTENT);
        // Measure the widest text row so the popup fits the longest label
        // (simple_list_item_1 is match_parent-width, which the ListPopupWindow
        // internal measure pass collapses to ~0; setContentWidth forces a sane width).
        listPopupWindow.setContentWidth(measureMaxContentWidth(context, adapter));
        listPopupWindow.setOnItemClickListener((parent, view, position, id1) -> {
            int actionIndex = adapter.actionIndexForPosition(position);
            if (actionIndex >= 0 && actionIndex < actionIds.length) {
                handleMoreAction(actionIds[actionIndex], context);
            }
            listPopupWindow.dismiss();
            mMoreActionPopup = null;
        });
        mMoreActionPopup = listPopupWindow;
        listPopupWindow.show();
    }

    /**
     * Dismisses the shown overflow popup, if any. Called when this card's view
     * tree detaches from the window (e.g. BACK pops the page while the popup
     * is open) and from {@link #dispose(Activity)}: the popup lives in its own
     * window, so without this it stays floating above whatever screen is
     * resumed, orphaned, until an outside tap. Dismissing inside the detach
     * callback is safe — the popup is a separate window from this view tree.
     */
    private void dismissMoreActionPopup() {
        if (mMoreActionPopup != null) {
            if (mMoreActionPopup.isShowing()) {
                mMoreActionPopup.dismiss();
            }
            mMoreActionPopup = null;
        }
    }

    private static int measureMaxContentWidth(Context context, MoreActionAdapter adapter) {
        int maxWidth = 0;
        View measureView = null;
        for (int i = 0; i < adapter.getCount(); i++) {
            if (adapter.getItemViewType(i) != 0) {
                continue;
            }
            measureView = adapter.getView(i, measureView, null);
            // getView inflates simple_list_item_1 with a null parent, so the view
            // has no LayoutParams — TextView.checkForRelayout() crashes on setText
            // without one. Assign one before measuring.
            if (measureView.getLayoutParams() == null) {
                measureView.setLayoutParams(new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            measureView.measure(
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int w = measureView.getMeasuredWidth();
            if (w > maxWidth) {
                maxWidth = w;
            }
        }
        // Add horizontal padding so labels aren't flush against the popup edges.
        float density = context.getResources().getDisplayMetrics().density;
        return maxWidth + (int) (32 * density);
    }

    private static final Object DIVIDER = new Object();

    private void handleMoreAction(int id, Context context) {
        if (mSelectionMode) {
            // same guard as showMoreActionList: selection mode no-ops the
            // overflow actions
            return;
        }
        if (id == R.id.menu_item_stock_movements) {
            Long itemId = mItemState.getValue().getItemId();
            mNavigator.push(Routes.ITEM_STOCK_MOVEMENTS_PAGE,
                    ItemStockMovementsPage.Args.with(itemId));
        } else if (id == R.id.menu_item_usage_list) {
            Long itemId = mItemState.getValue().getItemId();
            mNavigator.push(Routes.ITEM_USAGES_PAGE,
                    ItemUsagesPage.Args.with(itemId));
        } else if (id == R.id.menu_item_purchase_list) {
            Long itemId = mItemState.getValue().getItemId();
            mNavigator.push(Routes.ITEM_PURCHASES_PAGE,
                    ItemPurchasesPage.Args.with(itemId));
        } else if (id == R.id.menu_item_maintenance_list) {
            Long itemId = mItemState.getValue().getItemId();
            mNavigator.push(Routes.ITEM_MAINTENANCES_PAGE,
                    ItemMaintenancesPage.Args.with(itemId));
        } else if (id == R.id.menu_item_reminder_list) {
            Long itemId = mItemState.getValue().getItemId();
            mNavigator.push(Routes.ITEM_REMINDERS_PAGE,
                    ItemRemindersPage.Args.with(itemId));
        } else if (id == R.id.menu_item_lending_list) {
            Long itemId = mItemState.getValue().getItemId();
            mNavigator.push(Routes.ITEM_LENDINGS_PAGE,
                    ItemLendingsPage.Args.with(itemId));
        } else if (id == R.id.menu_item_add_to_checklist) {
            ItemState itemState = mItemState.getValue();
            if (itemState != null && itemState.getItemId() != null) {
                mNavigator.push(Routes.ITEM_CHECKLIST_SELECT_PAGE,
                        ItemChecklistSelectPage.Args.with(itemState.getItemId()));
            }
        } else if (id == R.id.menu_item_duplicate) {
            if (mOnItemDuplicateClicked != null) {
                mOnItemDuplicateClicked.itemItemSv_onItemDuplicateClicked(mItemState.getValue());
            }
        } else if (id == R.id.menu_item_open_off) {
            ItemState itemState = mItemState.getValue();
            if (itemState != null) {
                String url = UiUtils.buildOpenFoodFactsUrl(itemState.getItemBarcode());
                if (url != null) {
                    // context is the anchor's context (passed from the popup's
                    // click listener) — the same activity hosting this card
                    UiUtils.openWebUrl(context, TAG, url,
                            context.getString(m.co.rh.id.a_personal_stuff.base.
                                    R.string.error_no_app_to_open_link));
                }
            }
        } else if (id == R.id.menu_item_open_obf) {
            ItemState itemState = mItemState.getValue();
            if (itemState != null) {
                String url = UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_BEAUTY_FACTS, itemState.getItemBarcode());
                if (url != null) {
                    // context is the anchor's context (passed from the popup's
                    // click listener) — the same activity hosting this card
                    UiUtils.openWebUrl(context, TAG, url,
                            context.getString(m.co.rh.id.a_personal_stuff.base.
                                    R.string.error_no_app_to_open_link));
                }
            }
        } else if (id == R.id.menu_item_open_products_facts) {
            ItemState itemState = mItemState.getValue();
            if (itemState != null) {
                String url = UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_PRODUCTS_FACTS, itemState.getItemBarcode());
                if (url != null) {
                    // context is the anchor's context (passed from the popup's
                    // click listener) — the same activity hosting this card
                    UiUtils.openWebUrl(context, TAG, url,
                            context.getString(m.co.rh.id.a_personal_stuff.base.
                                    R.string.error_no_app_to_open_link));
                }
            }
        } else if (id == R.id.menu_item_open_pet_facts) {
            ItemState itemState = mItemState.getValue();
            if (itemState != null) {
                String url = UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_PET_FOOD_FACTS, itemState.getItemBarcode());
                if (url != null) {
                    // context is the anchor's context (passed from the popup's
                    // click listener) — the same activity hosting this card
                    UiUtils.openWebUrl(context, TAG, url,
                            context.getString(m.co.rh.id.a_personal_stuff.base.
                                    R.string.error_no_app_to_open_link));
                }
            }
        } else if (id == R.id.menu_item_archive) {
            if (mOnItemArchiveClicked != null) {
                mOnItemArchiveClicked.itemItemSv_onItemArchiveClicked(mItemState.getValue());
            }
        } else if (id == R.id.menu_item_delete) {
            if (mOnItemDeleteClicked != null) {
                mOnItemDeleteClicked.itemItemSv_onItemDeleteClicked(mItemState.getValue());
            }
        }
    }

    public void setItemState(ItemState itemState) {
        mItemState.onNext(itemState);
    }

    public ItemState getItemState() {
        return mItemState.getValue();
    }

    /**
     * Enters/exits bulk-selection mode on this card. Entering shows the
     * checkbox, re-anchors the content rows right of it (via the
     * detailed-selection ConstraintSet, applied by the compact subscriber —
     * re-emitting the compact subject here applies the matching set) and
     * hides every action button (also dismissing an open overflow popup);
     * exiting restores the normal owners. The applied ConstraintSet
     * snapshots the XML visibility, so the overrides are re-asserted after
     * every ConstraintSet applyTo (see createView).
     */
    public void setSelectionMode(boolean selectionMode) {
        if (mSelectionMode == selectionMode) {
            return;
        }
        mSelectionMode = selectionMode;
        mSelected = false;
        if (selectionMode) {
            // an open overflow popup would float over the selection UI
            dismissMoreActionPopup();
        }
        // re-emit the CURRENT compact value so the compact subscriber picks
        // the constraint set matching the new mode (BehaviorSubject delivers
        // every emission — re-apply is idempotent, and rows flipped while
        // detached need it to re-solve their constraints)
        mCompact.onNext(isCompact());
        ItemState current = mItemState.getValue();
        if (current != null) {
            mItemState.onNext(current);
        }
    }

    /**
     * Binds this card's checked state (rendered by the selection checkbox).
     * Re-publishes the bound item so the checkbox re-renders — the same
     * cheap re-publish trick {@link #setLocationPaths(Map)} uses.
     */
    public void setSelected(boolean selected) {
        if (mSelected == selected) {
            return;
        }
        mSelected = selected;
        ItemState current = mItemState.getValue();
        if (current != null) {
            mItemState.onNext(current);
        }
    }

    public void setOnItemEditClicked(OnItemEditClicked onItemEditClicked) {
        mOnItemEditClicked = onItemEditClicked;
    }

    public void setOnItemDeleteClicked(OnItemDeleteClicked onItemDeleteClicked) {
        mOnItemDeleteClicked = onItemDeleteClicked;
    }

    public void setOnItemDuplicateClicked(OnItemDuplicateClicked onItemDuplicateClicked) {
        mOnItemDuplicateClicked = onItemDuplicateClicked;
    }

    public void setOnItemArchiveClicked(OnItemArchiveClicked onItemArchiveClicked) {
        mOnItemArchiveClicked = onItemArchiveClicked;
    }

    public void setOnItemLongClicked(OnItemLongClicked onItemLongClicked) {
        mOnItemLongClicked = onItemLongClicked;
    }

    public interface OnItemEditClicked {
        void itemItemSv_onItemEditClicked(ItemState itemState);
    }

    public interface OnItemDeleteClicked {
        void itemItemSv_onItemDeleteClicked(ItemState itemState);
    }

    public interface OnItemDuplicateClicked {
        void itemItemSv_onItemDuplicateClicked(ItemState itemState);
    }

    public interface OnItemArchiveClicked {
        void itemItemSv_onItemArchiveClicked(ItemState itemState);
    }

    /**
     * Long-press on the card (the whole card is the touch target). Fired
     * unconditionally; the receiver decides whether it means anything
     * (ItemListSV toggles the row only while selection mode is active).
     */
    public interface OnItemLongClicked {
        void itemItemSv_onItemLongClicked(ItemState itemState);
    }

    /**
     * Adapter backing the more-actions popup. Supports two view types: a
     * standard text row ({@code android.R.layout.simple_list_item_1}, which is
     * pre-styled to be readable in a {@link ListPopupWindow}) and a divider
     * row (a 1dp hairline) used to separate the Duplicate action.
     */
    private static class MoreActionAdapter extends BaseAdapter {
        private static final int VIEW_TYPE_TEXT = 0;
        private static final int VIEW_TYPE_DIVIDER = 1;

        private final Context mContext;
        private final Object[] mItems;

        MoreActionAdapter(Context context, Object[] items) {
            mContext = context;
            mItems = items;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return mItems[position] == DIVIDER ? VIEW_TYPE_DIVIDER : VIEW_TYPE_TEXT;
        }

        @Override
        public boolean isEnabled(int position) {
            return mItems[position] != DIVIDER;
        }

        @Override
        public int getCount() {
            return mItems.length;
        }

        @Override
        public Object getItem(int position) {
            return mItems[position];
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        /**
         * Map a list position to the index of the corresponding action id in
         * the caller's actionIds array, skipping divider rows.
         */
        int actionIndexForPosition(int position) {
            int actionIndex = -1;
            for (int i = 0; i <= position; i++) {
                if (mItems[i] != DIVIDER) {
                    actionIndex++;
                }
            }
            return actionIndex;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (getItemViewType(position) == VIEW_TYPE_DIVIDER) {
                if (convertView == null) {
                    View divider = new View(mContext);
                    float density = mContext.getResources().getDisplayMetrics().density;
                    int dividerHeightPx = Math.max(1, (int) (1 * density));
                    divider.setLayoutParams(new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dividerHeightPx));
                    TypedValue outValue = new TypedValue();
                    mContext.getTheme().resolveAttribute(
                            android.R.attr.listDivider, outValue, true);
                    divider.setBackgroundResource(outValue.resourceId);
                    convertView = divider;
                }
                return convertView;
            }
            if (convertView == null) {
                convertView = LayoutInflater.from(mContext)
                        .inflate(android.R.layout.simple_list_item_1, parent, false);
            }
            ((TextView) convertView).setText((String) mItems[position]);
            return convertView;
        }
    }
}
