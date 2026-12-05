package m.co.rh.id.a_personal_stuff.app.ui.page;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.core.os.ConfigurationCompat;

import com.google.android.material.chip.Chip;
import com.google.android.material.textview.MaterialTextView;

import java.io.File;
import java.io.Serializable;
import java.math.BigDecimal;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Function;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.CompositeDisposable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import m.co.rh.id.a_personal_stuff.R;
import m.co.rh.id.a_personal_stuff.app.provider.command.DeleteItemImageCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.DeleteItemTagCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.NewItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.NewItemImageCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.NewItemTagCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.QueryItemCmd;
import m.co.rh.id.a_personal_stuff.app.provider.command.UpdateItemCmd;
import m.co.rh.id.a_personal_stuff.app.ui.component.adapter.ItemSuggestionAdapter;
import m.co.rh.id.a_personal_stuff.app.ui.component.adapter.SuggestionAdapter;
import m.co.rh.id.a_personal_stuff.barcode.ui.NavBarcodeConfig;
import m.co.rh.id.a_personal_stuff.base.constants.Routes;
import m.co.rh.id.a_personal_stuff.base.entity.Item;
import m.co.rh.id.a_personal_stuff.base.entity.ItemImage;
import m.co.rh.id.a_personal_stuff.base.entity.ItemLocation;
import m.co.rh.id.a_personal_stuff.base.entity.ItemTag;
import m.co.rh.id.a_personal_stuff.base.model.ItemState;
import m.co.rh.id.a_personal_stuff.base.provider.IStatefulViewProvider;
import m.co.rh.id.a_personal_stuff.base.provider.component.ItemFileHelper;
import m.co.rh.id.a_personal_stuff.base.provider.notifier.ItemChangeNotifier;
import m.co.rh.id.a_personal_stuff.base.rx.RxDisposer;
import m.co.rh.id.a_personal_stuff.base.ui.component.AppBarSV;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.ImageSV;
import m.co.rh.id.a_personal_stuff.base.ui.page.common.SelectionPage;
import m.co.rh.id.a_personal_stuff.base.util.UiUtils;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.anavigator.NavRoute;
import m.co.rh.id.anavigator.StatefulView;
import m.co.rh.id.anavigator.annotation.NavInject;
import m.co.rh.id.anavigator.component.INavigator;
import m.co.rh.id.anavigator.component.NavOnActivityResult;
import m.co.rh.id.anavigator.component.NavOnRequestPermissionResult;
import m.co.rh.id.anavigator.component.NavPopCallback;
import m.co.rh.id.anavigator.component.RequireComponent;
import m.co.rh.id.anavigator.component.RequireNavRoute;
import m.co.rh.id.anavigator.extension.dialog.ui.NavExtDialogConfig;
import m.co.rh.id.aprovider.Provider;

public class ItemDetailPage extends StatefulView<Activity> implements RequireNavRoute, RequireComponent<Provider>, NavOnActivityResult<Activity>, NavOnRequestPermissionResult<Activity>, NavPopCallback<Activity>, View.OnClickListener, Toolbar.OnMenuItemClickListener {

    private static final String TAG = ItemDetailPage.class.getName();

    // LOCKSTEP pair: label i opens the product page on OPEN_FACTS_HOSTS[i] —
    // keep both arrays in the same Food, Beauty, Products, Pet Food order
    // (SelectionPage pops the picked position, which indexes these arrays).
    private static final int[] OPEN_FACTS_LABEL_IDS = {
            R.string.open_in_open_food_facts,
            R.string.open_in_open_beauty_facts,
            R.string.open_in_open_products_facts,
            R.string.open_in_open_pet_facts};
    private static final String[] OPEN_FACTS_HOSTS = {
            UiUtils.HOST_OPEN_FOOD_FACTS,
            UiUtils.HOST_OPEN_BEAUTY_FACTS,
            UiUtils.HOST_OPEN_PRODUCTS_FACTS,
            UiUtils.HOST_OPEN_PET_FOOD_FACTS};

    @NavInject
    private transient INavigator mNavigator;
    private transient NavRoute mNavRoute;
    @NavInject
    private AppBarSV mAppBarSV;
    @NavInject
    private ImageSV mImageSV;

    private transient Provider mSvProvider;
    private transient ILogger mLogger;
    private transient ExecutorService mExecutorService;
    private transient NavExtDialogConfig mNavExtDialogConfig;
    private transient NavBarcodeConfig mNavBarcodeConfig;
    private transient ItemFileHelper mItemFileHelper;
    private transient RxDisposer mRxDisposer;
    private transient NewItemCmd mNewItemCmd;
    private transient DeleteItemImageCmd mDeleteItemImageCmd;
    private transient NewItemImageCmd mNewItemImageCmd;
    private transient DeleteItemTagCmd mDeleteItemTagCmd;
    private transient NewItemTagCmd mNewItemTagCmd;
    private transient QueryItemCmd mQueryItemCmd;
    private transient ItemChangeNotifier mItemChangeNotifier;
    private transient CompositeDisposable mCompositeDisposable;

    private ItemState mItemState;

    // Kept as fields so the location row can be re-rendered/hidden from the
    // rx subscriptions outside createView (like mInputMinAmount/mButtonOpenFacts).
    private transient MaterialTextView mTextLocation;
    private transient View mButtonClearLocation;
    /**
     * The id→breadcrumb map behind the location row, fetched in
     * provideComponent (NOT initState: initState is skipped on a
     * process-death restore, provideComponent always re-runs) and refreshed
     * on the location change flows below.
     */
    private transient Map<Long, String> mLocationPaths;

    private DateFormat mDateFormat;
    private transient EditText mInputMinAmount;
    private transient TextWatcher mNameTextWatcher;
    private transient TextWatcher mAmountTextWatcher;
    private transient TextWatcher mMinAmountTextWatcher;
    private transient TextWatcher mPriceTextWatcher;
    private transient TextWatcher mDescriptionTextWatcher;
    private transient TextWatcher mBarcodeTextWatcher;
    private transient Function<String, Collection<Item>> mBarcodeSuggestionQuery;
    private transient Function<String, Collection<String>> mTagSuggestionQuery;
    // Kept as a field so the barcode text watcher can toggle the button's
    // visibility outside createView; nulled in dispose like mInputMinAmount.
    private transient Button mButtonOpenFacts;

    public ItemDetailPage() {
        mAppBarSV = new AppBarSV(R.menu.page_item_detail);
        mImageSV = new ImageSV();
        // Sync the inline image to the index the user ends on in the
        // full-screen viewer (on-screen Back). Item Detail-specific behavior.
        mImageSV.setSyncIndexOnReturn(true);
    }

    @Override
    public void provideNavRoute(NavRoute navRoute) {
        mNavRoute = navRoute;
    }

    @Override
    public void provideComponent(Provider provider) {
        mSvProvider = provider.get(IStatefulViewProvider.class);
        mLogger = mSvProvider.get(ILogger.class);
        mExecutorService = mSvProvider.get(ExecutorService.class);
        mNavExtDialogConfig = mSvProvider.get(NavExtDialogConfig.class);
        mNavBarcodeConfig = mSvProvider.get(NavBarcodeConfig.class);
        mItemFileHelper = mSvProvider.get(ItemFileHelper.class);
        mRxDisposer = mSvProvider.get(RxDisposer.class);
        if (isUpdate()) {
            mNewItemCmd = mSvProvider.get(UpdateItemCmd.class);
            mDeleteItemImageCmd = mSvProvider.get(DeleteItemImageCmd.class);
            mNewItemImageCmd = mSvProvider.get(NewItemImageCmd.class);
        } else {
            mNewItemCmd = mSvProvider.get(NewItemCmd.class);
        }
        mDeleteItemTagCmd = mSvProvider.get(DeleteItemTagCmd.class);
        mNewItemTagCmd = mSvProvider.get(NewItemTagCmd.class);
        mQueryItemCmd = mSvProvider.get(QueryItemCmd.class);
        mItemChangeNotifier = mSvProvider.get(ItemChangeNotifier.class);
        mCompositeDisposable = new CompositeDisposable();
        // id→breadcrumb map for the location row: one fetch here, refreshed
        // whenever any location changes (a rename/re-parent/delete of ANY
        // location can change the path this row renders). NO itemAdded
        // refetch on purpose: stale-after-import-while-open is accepted (the
        // transient page re-fetches on open; the next location flow heals it).
        mRxDisposer.add("provideComponent_findLocationPaths",
                mQueryItemCmd.findLocationPaths()
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(locationPaths -> {
                            mLocationPaths = locationPaths;
                            updateLocationRow();
                        }));
        mRxDisposer.add("provideComponent_onItemLocationChanged",
                Flowable.mergeArray(
                                mItemChangeNotifier.getAddedItemLocationFlow(),
                                mItemChangeNotifier.getUpdatedItemLocationFlow(),
                                mItemChangeNotifier.getDeletedItemLocationFlow())
                        .observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemLocation ->
                                mRxDisposer.add("provideComponent_refetchLocationPaths",
                                        mQueryItemCmd.findLocationPaths()
                                                .observeOn(AndroidSchedulers.mainThread())
                                                .subscribe(locationPaths -> {
                                                    mLocationPaths = locationPaths;
                                                    updateLocationRow();
                                                }))));
        mNameTextWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void afterTextChanged(Editable editable) {
                String s = editable.toString();
                mItemState.setItemName(s);
                mNewItemCmd.valid(mItemState);
            }
        };
        mAmountTextWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void afterTextChanged(Editable editable) {
                String s = editable.toString();
                int amount;
                if (!s.isEmpty()) {
                    amount = Integer.parseInt(s);
                } else {
                    amount = 0;
                }
                mItemState.setItemAmount(amount);
                mNewItemCmd.valid(mItemState);
            }
        };
        mMinAmountTextWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void afterTextChanged(Editable editable) {
                String s = editable.toString();
                Integer minAmount = null;
                boolean parseFailed = false;
                if (!s.trim().isEmpty()) {
                    try {
                        minAmount = Integer.parseInt(s.trim());
                    } catch (NumberFormatException e) {
                        parseFailed = true;
                        mLogger.d(TAG, "Failed to set min amount, string val: " + s, e);
                    }
                }
                mItemState.setItemMinAmount(minAmount);
                if (parseFailed) {
                    // valid() treats a null min amount as valid and would clear
                    // the error, so surface the parse failure here until the
                    // value parses again and valid() runs
                    if (mInputMinAmount != null) {
                        mInputMinAmount.setError(mSvProvider.getContext()
                                .getString(R.string.min_amount_must_be_zero_or_more));
                    }
                } else {
                    mNewItemCmd.valid(mItemState);
                }
            }
        };
        mPriceTextWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void afterTextChanged(Editable editable) {
                String s = editable.toString();
                Locale locale = ConfigurationCompat.getLocales(mNavigator.getActivity().getResources().getConfiguration()).get(0);
                BigDecimal price = null;
                try {
                    Number number = NumberFormat.getInstance(locale).parse(s);
                    if (number != null) {
                        price = new BigDecimal(number.toString());
                    }
                } catch (Exception e) {
                    mLogger.d(TAG, "Failed to set price, string val: " + s + "||locale: " + locale, e);
                }
                mItemState.setItemPrice(price);
            }
        };
        mDescriptionTextWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void afterTextChanged(Editable editable) {
                String s = editable.toString();
                mItemState.setItemDescription(s);
            }
        };
        mBarcodeTextWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                // leave blank
            }

            @Override
            public void afterTextChanged(Editable editable) {
                String s = editable.toString();
                mItemState.setItemBarcode(s);
                updateOpenFactsButtonVisibility();
            }
        };
        mBarcodeSuggestionQuery = s -> {
            LinkedHashSet<Item> resultList = mQueryItemCmd.searchItemBarcode(s).blockingGet();
            List<Item> itemList = new ArrayList<>();
            for (Item item : resultList) {
                itemList.add(new ModelBarcodeDisplay(item));
            }
            return itemList;
        };
        mTagSuggestionQuery = s -> {
            Set<String> stringSet = mQueryItemCmd.searchItemTag(s).blockingGet();
            Collection<ItemTag> tagSet = mItemState.getItemTags();
            if (!tagSet.isEmpty()) {
                for (ItemTag itemTag : tagSet) {
                    stringSet.remove(itemTag.tag);
                }
            }
            return stringSet;
        };
    }

    @Override
    protected void initState(Activity activity) {
        super.initState(activity);
        mDateFormat = new SimpleDateFormat("dd MMM yyyy, HH:mm");
        if (isUpdate()) {
            mItemState = getItemStateArgs();
        } else {
            mItemState = new ItemState();
        }
    }

    @SuppressLint("SetTextI18n")
    @Override
    protected View createView(Activity activity, ViewGroup container) {
        View rootLayout = activity.getLayoutInflater().inflate(R.layout.page_item_detail, container, false);
        Locale locale = ConfigurationCompat.getLocales(activity.getResources().getConfiguration()).get(0);
        EditText inputName = rootLayout.findViewById(R.id.input_text_name);
        inputName.addTextChangedListener(mNameTextWatcher);
        EditText inputAmount = rootLayout.findViewById(R.id.input_text_amount);
        inputAmount.addTextChangedListener(mAmountTextWatcher);
        EditText inputMinAmount = rootLayout.findViewById(R.id.input_text_min_amount);
        mInputMinAmount = inputMinAmount;
        inputMinAmount.addTextChangedListener(mMinAmountTextWatcher);
        EditText inputPrice = rootLayout.findViewById(R.id.input_text_price);
        inputPrice.addTextChangedListener(mPriceTextWatcher);
        EditText inputDescription = rootLayout.findViewById(R.id.input_text_description);
        inputDescription.addTextChangedListener(mDescriptionTextWatcher);
        AutoCompleteTextView inputBarcode = rootLayout.findViewById(R.id.input_text_barcode);
        inputBarcode.addTextChangedListener(mBarcodeTextWatcher);
        inputBarcode.setThreshold(1);
        inputBarcode.setAdapter(new ItemSuggestionAdapter
                (activity, R.layout.adapter_item_barcode, mBarcodeSuggestionQuery));
        inputBarcode.setOnItemClickListener((parent, view, position, id) -> {
            // suggestion rows are ModelBarcodeDisplay: the full item behind
            // the barcode the user just picked (default text replacement kept)
            Item item = (Item) parent.getItemAtPosition(position);
            offerPrefill(item);
        });
        EditText inputExpiredDateTime = rootLayout.findViewById(R.id.input_text_expired_date_time);
        inputExpiredDateTime.setOnClickListener(this);
        ViewGroup tagDisplayContainer = rootLayout.findViewById(R.id.container_tag_display);
        AutoCompleteTextView tagText = rootLayout.findViewById(R.id.input_text_tag);
        tagText.setThreshold(1);
        tagText.setAdapter(new SuggestionAdapter
                (activity, android.R.layout.select_dialog_item, mTagSuggestionQuery));
        View containerAmount = rootLayout.findViewById(R.id.container_amount);
        Button amountPlus1 = containerAmount.findViewById(R.id.button_plus_1);
        amountPlus1.setOnClickListener(this);
        Button amountMinus1 = containerAmount.findViewById(R.id.button_minus_1);
        amountMinus1.setOnClickListener(this);
        Button scanBarcode = rootLayout.findViewById(R.id.button_scan_barcode);
        scanBarcode.setOnClickListener(this);
        mButtonOpenFacts = rootLayout.findViewById(R.id.button_open_facts);
        mButtonOpenFacts.setOnClickListener(this);
        // initial visibility for a restored/loaded barcode (further updates
        // come from the barcode text watcher and scan results)
        updateOpenFactsButtonVisibility();
        Button clearExpiredDateTimeButton = rootLayout.findViewById(R.id.button_clear_expired_date_time);
        clearExpiredDateTimeButton.setOnClickListener(this);
        Button addTagButton = rootLayout.findViewById(R.id.button_add_tag);
        addTagButton.setOnClickListener(this);
        mTextLocation = rootLayout.findViewById(R.id.text_location);
        mTextLocation.setOnClickListener(this);
        mButtonClearLocation = rootLayout.findViewById(R.id.button_clear_location);
        mButtonClearLocation.setOnClickListener(this);
        // initial render for a restored form state; later renders come from
        // the paths-map subscriptions and the picker result
        updateLocationRow();
        ViewGroup containerImageComponent = rootLayout.findViewById(R.id.container_image_component);
        containerImageComponent.addView(mImageSV.buildView(activity, containerImageComponent));
        String title;
        if (isUpdate()) {
            title = activity.getString(R.string.title_update_item);
        } else {
            title = activity.getString(R.string.title_add_item);
        }
        mAppBarSV.setTitle(title);
        mAppBarSV.setMenuItemClick(this);
        ViewGroup containerAppBar = rootLayout.findViewById(R.id.container_app_bar);
        containerAppBar.addView(mAppBarSV.buildView(activity, containerAppBar));
        mRxDisposer.add("createView_onItemChanged",
                mItemState.getItemFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(item -> {
                            inputName.setText(item.name);
                            inputAmount.setText(String.valueOf(item.amount));
                            if (item.minAmount != null) {
                                String minAmount = String.valueOf(item.minAmount);
                                if (!minAmount.contentEquals(inputMinAmount.getText())) {
                                    inputMinAmount.setText(minAmount);
                                }
                            } else if (inputMinAmount.getText().length() > 0) {
                                inputMinAmount.setText(null);
                            }
                            if (item.price != null) {
                                inputPrice.setText(NumberFormat.getInstance(locale)
                                        .format(item.price));
                            } else {
                                inputPrice.setText(null);
                            }
                            inputDescription.setText(item.description);
                            inputBarcode.setText(item.barcode);
                            if (item.expiredDateTime != null) {
                                inputExpiredDateTime.setText(mDateFormat.format(item.expiredDateTime));
                            } else {
                                inputExpiredDateTime.setText(null);
                            }
                        }));
        mRxDisposer.add("createView_onItemTagsChanged",
                mItemState.getItemTagsFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(itemTags -> {
                            tagDisplayContainer.removeAllViews();
                            if (!itemTags.isEmpty()) {
                                boolean isUpdate = isUpdate();
                                for (ItemTag itemTag : itemTags) {
                                    Chip chip = new Chip(activity);
                                    chip.setText(itemTag.tag);
                                    chip.setOnCloseIconClickListener(view -> {
                                        tagDisplayContainer.removeView(chip);
                                        chip.setOnCloseIconClickListener(null);
                                        TreeSet<ItemTag> tagSet = mItemState.getItemTags();
                                        tagSet.remove(itemTag);
                                        if (isUpdate && itemTag.id != null) {
                                            Context context = activity.getApplicationContext();
                                            mCompositeDisposable.add(mDeleteItemTagCmd.execute(itemTag)
                                                    .observeOn(AndroidSchedulers.mainThread())
                                                    .subscribe((deletedNoteTag, throwable) -> {
                                                        String successMessage = context.getString(R.string.success_deleting_tag);
                                                        if (throwable != null) {
                                                            Throwable cause = throwable.getCause();
                                                            if (cause == null) cause = throwable;
                                                            mLogger
                                                                    .e(TAG, cause.getMessage(), cause);
                                                        } else {
                                                            mLogger
                                                                    .i(TAG, successMessage);
                                                        }
                                                    }));
                                        }
                                    });
                                    chip.setCloseIconVisible(true);
                                    tagDisplayContainer.addView(chip);
                                }
                                tagDisplayContainer.setVisibility(View.VISIBLE);
                            } else {
                                tagDisplayContainer.setVisibility(View.GONE);
                            }
                        }));
        mRxDisposer.add("createView_onItemImageChanged",
                mItemState.getItemImagesFlow().observeOn(Schedulers.from(mExecutorService))
                        .subscribe(itemImages -> {
                            if (!itemImages.isEmpty()) {
                                List<File> imageFiles = new ArrayList<>();
                                for (ItemImage itemImage : itemImages) {
                                    File file = mItemFileHelper.getItemImage(itemImage.fileName);
                                    imageFiles.add(file);
                                }
                                mImageSV.setImageFiles(imageFiles);
                            } else {
                                mImageSV.setImageFiles(null);
                            }
                        }));
        mRxDisposer.add("createView_onImageSv_addFile",
                mImageSV.getAddFileSubject()
                        .observeOn(Schedulers.from(mExecutorService))
                        .subscribe(imageFile -> {
                            String imageFileName = imageFile.getName();
                            Future<File> itemImageFile = mExecutorService.submit(() -> mItemFileHelper.createItemImage(Uri.fromFile(imageFile),
                                    imageFileName));
                            Future<File> itemImageThumbnail = mExecutorService.submit(() -> mItemFileHelper.createItemImageThumbnail(Uri.fromFile(imageFile),
                                    imageFileName));
                            try {
                                itemImageThumbnail.get();
                                File addImageFile = itemImageFile.get();
                                ItemImage itemImage = new ItemImage();
                                itemImage.fileName = addImageFile.getName();
                                if (isUpdate()) {
                                    itemImage.itemId = mItemState.getItemId();
                                    itemImage = mNewItemImageCmd.execute(itemImage).blockingGet();
                                    mLogger.i(TAG, mSvProvider.getContext()
                                            .getString(R.string.success_add_item_image));
                                }
                                List<ItemImage> itemImageList = mItemState.getItemImages();
                                itemImageList.add(itemImage);
                                mImageSV.addImage(addImageFile);
                            } catch (Throwable throwable) {
                                mLogger.e(TAG, throwable.getMessage(), throwable);
                            }
                        }));
        mRxDisposer.add("createView_onImageSv_deletedFile",
                mImageSV.getDeletedFileSubject()
                        .observeOn(Schedulers.from(mExecutorService))
                        .subscribe(imageFile -> {
                            String imageFileName = imageFile.getName();
                            ItemImage deletedItemImage = null;
                            List<ItemImage> itemImageList = mItemState.getItemImages();
                            for (ItemImage itemImage : itemImageList) {
                                if (imageFileName.equals(itemImage.fileName)) {
                                    deletedItemImage = itemImage;
                                }
                            }
                            if (deletedItemImage != null) {
                                itemImageList.remove(deletedItemImage);
                                if (isUpdate()) {
                                    mRxDisposer.add("createView_onImageSv_deletedFile_deleteItemImage",
                                            mDeleteItemImageCmd.execute(Collections.singletonList(deletedItemImage))
                                                    .observeOn(AndroidSchedulers.mainThread())
                                                    .subscribe((itemImages, throwable) -> {
                                                        if (throwable != null) {
                                                            Throwable cause = throwable.getCause();
                                                            if (cause == null) cause = throwable;
                                                            mLogger.e(TAG, cause.getMessage(), cause);
                                                        } else {
                                                            mLogger.i(TAG,
                                                                    mSvProvider.getContext()
                                                                            .getString(R.string.success_delete_item_image));
                                                        }
                                                    })
                                    );
                                }
                            }
                        }));
        mRxDisposer.add("createView_onItemNameValid",
                mNewItemCmd.getNameValidFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(s -> {
                            if (!s.isEmpty()) {
                                inputName.setError(s);
                            } else {
                                inputName.setError(null);
                            }
                        }));
        mRxDisposer.add("createView_onItemAmountValid",
                mNewItemCmd.getAmountValidFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(s -> {
                            if (!s.isEmpty()) {
                                inputAmount.setError(s);
                            } else {
                                inputAmount.setError(null);
                            }
                        }));
        mRxDisposer.add("createView_onItemMinAmountValid",
                mNewItemCmd.getMinAmountValidFlow().observeOn(AndroidSchedulers.mainThread())
                        .subscribe(s -> {
                            if (!s.isEmpty()) {
                                inputMinAmount.setError(s);
                            } else {
                                inputMinAmount.setError(null);
                            }
                        }));
        return rootLayout;
    }

    @Override
    public void dispose(Activity activity) {
        if (mSvProvider != null) {
            mSvProvider.dispose();
            mSvProvider = null;
        }
        mAppBarSV.dispose(activity);
        mAppBarSV = null;
        mImageSV.dispose(activity);
        mImageSV = null;
        mInputMinAmount = null;
        mButtonOpenFacts = null;
        mTextLocation = null;
        mButtonClearLocation = null;
        if (mCompositeDisposable != null) {
            mCompositeDisposable.dispose();
            mCompositeDisposable = null;
        }
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.button_plus_1) {
            ViewParent viewParent = view.getParent();
            if (viewParent instanceof ViewGroup) {
                if (((ViewGroup) viewParent).getId() == R.id.container_amount) {
                    mItemState.increaseItemAmount(1);
                }
            }
        } else if (id == R.id.button_minus_1) {
            ViewParent viewParent = view.getParent();
            if (viewParent instanceof ViewGroup) {
                if (((ViewGroup) viewParent).getId() == R.id.container_amount) {
                    mItemState.decreaseItemAmount(1);
                }
            }
        } else if (id == R.id.button_scan_barcode) {
            // `this` as NavPopCallback so the result handling survives process
            // death (lambdas don't); dispatched by route in onPop
            mNavigator.push(mNavBarcodeConfig.route_scanBarcodePage(), this);
        } else if (id == R.id.button_open_facts) {
            // SelectionPage takes string resource ids (it resolves them itself)
            // and pops the picked position, which indexes OPEN_FACTS_HOSTS
            List<Integer> labelIds = new ArrayList<>();
            for (int labelId : OPEN_FACTS_LABEL_IDS) {
                labelIds.add(labelId);
            }
            mNavigator.push(Routes.COMMON_SELECTION, SelectionPage.Args.with(null, labelIds), this);
        } else if (id == R.id.button_clear_expired_date_time) {
            mItemState.updateItemExpiredDateTime(null);
        } else if (id == R.id.button_add_tag) {
            ViewGroup viewGroup = (ViewGroup) view.getParent();
            EditText tagText = viewGroup.findViewById(R.id.input_text_tag);
            String tag = tagText.getText().toString();
            tagText.setText(null);
            if (!tag.isEmpty()) {
                ItemTag itemTag = new ItemTag();
                itemTag.tag = tag;
                if (isUpdate()) {
                    itemTag.itemId = mItemState.getItemId();
                    mCompositeDisposable.add(
                            mNewItemTagCmd.execute(itemTag)
                                    .observeOn(AndroidSchedulers.mainThread())
                                    .subscribe((itemTag1, throwable) -> {
                                if (throwable != null) {
                                    Throwable cause = throwable.getCause();
                                    if (cause == null) cause = throwable;
                                    mLogger.e(TAG, cause.getMessage(), cause);
                                } else {
                                    mItemState.addItemTag(itemTag);
                                    mLogger.i(TAG, mSvProvider.getContext()
                                            .getString(R.string.success_add_item_tag));
                                }
                            })
                    );
                } else {
                    mItemState.addItemTag(itemTag);
                }

            }
        } else if (id == R.id.text_location) {
            // open the picker pre-highlighted on the current location (both
            // modes; the result handling survives process death via `this` -
            // dispatched by result type in onPop)
            ItemLocation currentLocation = mItemState.getItemLocation();
            mNavigator.push(Routes.ITEM_LOCATION_PICKER_PAGE,
                    LocationPickerPage.Args.pick(currentLocation == null
                            ? null : currentLocation.id), this);
        } else if (id == R.id.button_clear_location) {
            applyPickedLocation(null);
        } else if (id == R.id.input_text_expired_date_time) {
            mNavigator.push(mNavExtDialogConfig.route_dateTimePickerDialog(),
                    mNavExtDialogConfig.args_dateTimePickerDialog(true, mItemState.getItemExpiredDateTime())
                    , (navigator, navRoute, activity, currentView) -> updateExpiredDateTime(navRoute));
        }
    }

    private void updateBarcodeResult(NavRoute navRoute) {
        String barcode = mNavBarcodeConfig.result_scanBarcodePage_barcode(navRoute);
        if (barcode != null) {
            // null means the scanner was cancelled - keep the current barcode
            mItemState.updateBarcode(barcode);
            updateOpenFactsButtonVisibility();
            // scan-to-prefill: a unique barcode match offers to copy that
            // item's plain fields into the form
            mRxDisposer.add("updateBarcodeResult",
                    mQueryItemCmd.findItemStatesByBarcode(barcode)
                            .observeOn(AndroidSchedulers.mainThread())
                            .subscribe((itemStates, throwable) -> {
                                if (throwable != null) {
                                    Throwable cause = throwable.getCause();
                                    if (cause == null) cause = throwable;
                                    mLogger.e(TAG, cause.getMessage(), cause);
                                    return;
                                }
                                if (itemStates.size() == 1) {
                                    offerPrefill(itemStates.get(0).getItem());
                                }
                            }));
        }
    }

    /**
     * Restorable pop callback for the pushes that pass {@code this}: the
     * barcode scanner page and the COMMON_SELECTION "open in" picker. Branches
     * by result type / route name so each push resumes its own handling even
     * after process death (inline lambdas would not survive it).
     */
    @Override
    public void onPop(INavigator navigator, NavRoute navRoute, Activity activity, View currentView) {
        Serializable result = navRoute.getRouteResult();
        if (result instanceof Integer) {
            // COMMON_SELECTION popped back the picked position
            openFactsFromSelection((Integer) result, activity);
        } else if (result instanceof LocationPickerPage.Result) {
            LocationPickerPage.Result locationResult = LocationPickerPage.Result.of(navRoute);
            if (locationResult != null) {
                applyPickedLocation(locationResult.getPicked());
            }
        } else if (mNavBarcodeConfig.route_scanBarcodePage().equals(navRoute.getRouteName())) {
            updateBarcodeResult(navRoute);
        }
    }

    /**
     * Applies the location picker's result (a picked location, or null =
     * the "No location" row / clear button) to the form state. In update
     * mode it persists IMMEDIATELY, mirroring the tag commands: location is
     * a column ON the item row (item.location_id), so there is no dedicated
     * child-row command - the same {@link UpdateItemCmd} the form's other
     * item fields go through at save (mNewItemCmd IS the UpdateItemCmd
     * instance in update mode) runs right away. New-item mode keeps the
     * choice in mItemState for insertItem to carry (location_id is an item
     * column).
     * <p>
     * Because that immediate persist writes the WHOLE row, it is gated by
     * the same {@code valid()} check the save button uses: a location pick
     * must not silently write an invalid mid-edit row (e.g. one whose name
     * was cleared). When invalid, the pick still lands in the form state
     * (it goes out with the next successful save) but the row write is
     * skipped and the validation error is surfaced exactly like the save
     * button does.
     */
    private void applyPickedLocation(ItemLocation itemLocation) {
        mItemState.getItem().locationId = itemLocation == null ? null : itemLocation.id;
        if (itemLocation != null) {
            mItemState.setItemLocation(itemLocation);
        } else {
            mItemState.clearItemLocation();
        }
        updateLocationRow();
        if (isUpdate()) {
            if (!mNewItemCmd.valid(mItemState)) {
                // same user-visible feedback as pressing save on an invalid
                // form (valid() also refreshed the field error states)
                mLogger.i(TAG, mNewItemCmd.getValidationError());
                return;
            }
            Context context = mSvProvider.getContext();
            mRxDisposer.add("applyPickedLocation_persist",
                    mNewItemCmd.execute(mItemState).observeOn(AndroidSchedulers.mainThread())
                            .subscribe((itemState, throwable) -> {
                                if (throwable != null) {
                                    Throwable cause = throwable.getCause();
                                    if (cause == null) cause = throwable;
                                    mLogger.e(TAG, cause.getMessage(), cause);
                                } else {
                                    mLogger.i(TAG, context.getString(R.string.success_updating_location));
                                }
                            }));
        }
    }

    /**
     * Re-renders the location row from the form state: the breadcrumb path
     * (id→path map, falling back to the location's own name while the map
     * has not loaded or lacks the entry) when a location is set, the
     * form_location hint otherwise; the clear button only shows when there
     * is something to clear.
     */
    private void updateLocationRow() {
        if (mTextLocation == null || mButtonClearLocation == null) {
            return;
        }
        ItemLocation itemLocation = mItemState == null ? null : mItemState.getItemLocation();
        if (itemLocation == null || itemLocation.id == null) {
            mTextLocation.setText(null);
            mTextLocation.setHint(R.string.form_location);
            mButtonClearLocation.setVisibility(View.GONE);
            return;
        }
        String locationPath = mLocationPaths == null ? null : mLocationPaths.get(itemLocation.id);
        mTextLocation.setText(locationPath != null ? locationPath : itemLocation.name);
        mTextLocation.setHint(null);
        mButtonClearLocation.setVisibility(View.VISIBLE);
    }

    /**
     * Opens the picked sibling database's product page for the current
     * barcode. No-ops on an out-of-range index or a null/blank barcode.
     */
    private void openFactsFromSelection(int selectedIndex, Activity activity) {
        if (selectedIndex < 0 || selectedIndex >= OPEN_FACTS_HOSTS.length) {
            return;
        }
        String barcode = mItemState.getItemBarcode();
        if (barcode == null || barcode.trim().isEmpty()) {
            return;
        }
        String url = UiUtils.buildOpenFactsUrl(OPEN_FACTS_HOSTS[selectedIndex], barcode);
        if (url != null) {
            UiUtils.openWebUrl(activity, TAG, url,
                    activity.getString(m.co.rh.id.a_personal_stuff.base.R.string.error_no_app_to_open_link));
        }
    }

    /**
     * Shows the "view product online" button only when the form carries a
     * barcode to open (same blank test as the item card's overflow entry).
     */
    private void updateOpenFactsButtonVisibility() {
        if (mButtonOpenFacts == null) {
            return;
        }
        String barcode = mItemState.getItemBarcode();
        if (barcode == null || barcode.trim().isEmpty()) {
            mButtonOpenFacts.setVisibility(View.GONE);
        } else {
            mButtonOpenFacts.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Offers to copy the plain fields of the item carrying the current
     * barcode into this form (add AND edit mode). Re-scanning / re-selecting
     * the item being edited itself is skipped. Never mutates anything before
     * the user confirms the dialog.
     */
    private void offerPrefill(Item sourceItem) {
        if (isUpdate() && sourceItem.id != null
                && sourceItem.id.equals(mItemState.getItemId())) {
            return;
        }
        Context context = mSvProvider.getContext();
        String title = context.getString(R.string.title_prefill_item);
        String message = context.getString(R.string.confirm_prefill_item_, sourceItem.name);
        mNavigator.push(mNavExtDialogConfig.route_confirmDialog(),
                mNavExtDialogConfig.args_confirmDialog(title, message),
                (navigator, navRoute, activity, currentView) -> confirmPrefill(navRoute, sourceItem));
    }

    private void confirmPrefill(NavRoute navRoute, Item sourceItem) {
        Boolean isConfirm = mNavExtDialogConfig.result_confirmDialog(navRoute);
        if (isConfirm != null && isConfirm) {
            // build from the LIVE current item so id/archived/created/updated
            // survive in both modes, then overwrite ONLY the plain fields from
            // the source: barcode is identical already / already in the field,
            // images and tags are persisted separately (copying them here would
            // overwrite the row on save or clash with edit-mode commands)
            Item item = mItemState.getItem();
            item.name = sourceItem.name;
            item.amount = sourceItem.amount;
            item.minAmount = sourceItem.minAmount;
            item.price = sourceItem.price;
            item.description = sourceItem.description;
            item.expiredDateTime = sourceItem.expiredDateTime;
            mItemState.updateItem(item);
        }
    }

    private void updateExpiredDateTime(NavRoute navRoute) {
        Date selectedDate = mNavExtDialogConfig.result_dateTimePickerDialog(navRoute);
        if (selectedDate != null) {
            mItemState.updateItemExpiredDateTime(selectedDate);
        }
    }

    private boolean isUpdate() {
        return getItemStateArgs() != null;
    }

    private ItemState getItemStateArgs() {
        Args args = Args.of(mNavRoute);
        if (args != null) {
            return args.itemState;
        }
        return null;
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_save) {
            if (mNewItemCmd.valid(mItemState)) {
                mRxDisposer.add("onMenuItemClick_save",
                        mNewItemCmd.execute(mItemState).observeOn(AndroidSchedulers.mainThread())
                                .subscribe((itemState, throwable) -> {
                                    if (throwable != null) {
                                        Throwable cause = throwable.getCause();
                                        if (cause == null) {
                                            cause = throwable;
                                        }
                                        mLogger.e(TAG, cause.getMessage(), cause);
                                    } else {
                                        Context context = mSvProvider.getContext();
                                        String msg;
                                        if (isUpdate()) {
                                            msg = context.getString(R.string.success_update_item_, itemState.getItemName());
                                        } else {
                                            msg = context.getString(R.string.success_add_item_, itemState.getItemName());
                                        }
                                        mLogger.i(TAG, msg);
                                        mNavigator.pop(Result.with(itemState));
                                    }
                                }));
            } else {
                String error = mNewItemCmd.getValidationError();
                mLogger.i(TAG, error);
            }
        }
        return false;
    }

    @Override
    public void onActivityResult(View currentView, Activity activity, INavigator INavigator, int requestCode, int resultCode, Intent data) {
        mImageSV.onActivityResult(currentView, activity, INavigator, requestCode, resultCode, data);
    }

    @Override
    public void onRequestPermissionsResult(View currentView, Activity activity, INavigator INavigator, int requestCode, String[] permissions, int[] grantResults) {
        mImageSV.onRequestPermissionsResult(currentView, activity, INavigator, requestCode, permissions, grantResults);
    }

    static class Result implements Serializable {
        static Result with(ItemState itemState) {
            Result result = new Result();
            result.itemState = itemState;
            return result;
        }

        private ItemState itemState;
    }

    public static class Args implements Serializable {
        public static Args forUpdate(ItemState itemState) {
            Args args = new Args();
            args.itemState = itemState;
            return args;
        }

        static Args of(NavRoute navRoute) {
            if (navRoute != null) {
                Serializable arg = navRoute.getRouteArgs();
                if (arg instanceof Args) {
                    return (Args) arg;
                }
            }
            return null;
        }

        private ItemState itemState;
    }

    private static class ModelBarcodeDisplay extends Item {
        public ModelBarcodeDisplay(Item item) {
            id = item.id;
            name = item.name;
            amount = item.amount;
            minAmount = item.minAmount;
            price = item.price;
            description = item.description;
            barcode = item.barcode;
            expiredDateTime = item.expiredDateTime;
            createdDateTime = item.createdDateTime;
            updatedDateTime = item.updatedDateTime;
        }

        @NonNull
        @Override
        public String toString() {
            return barcode;
        }
    }
}
