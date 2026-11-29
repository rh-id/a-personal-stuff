package m.co.rh.id.a_personal_stuff.base.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class UiUtilsTest {

    @Test
    public void buildOpenFoodFactsUrl_normalBarcode() {
        assertEquals("https://world.openfoodfacts.org/product/3017620422003",
                UiUtils.buildOpenFoodFactsUrl("3017620422003"));
    }

    @Test
    public void buildOpenFoodFactsUrl_trimsSurroundingWhitespace() {
        assertEquals("https://world.openfoodfacts.org/product/3017620422003",
                UiUtils.buildOpenFoodFactsUrl("  3017620422003\t "));
    }

    @Test
    public void buildOpenFoodFactsUrl_encodesCharactersNeedingEscaping() {
        assertEquals("https://world.openfoodfacts.org/product/12%2F34",
                UiUtils.buildOpenFoodFactsUrl("12/34"));
        assertEquals("https://world.openfoodfacts.org/product/12%2034",
                UiUtils.buildOpenFoodFactsUrl("12 34"));
    }

    @Test
    public void buildOpenFoodFactsUrl_blankOrNullReturnsNull() {
        assertNull(UiUtils.buildOpenFoodFactsUrl(null));
        assertNull(UiUtils.buildOpenFoodFactsUrl(""));
        assertNull(UiUtils.buildOpenFoodFactsUrl("   "));
        assertNull(UiUtils.buildOpenFoodFactsUrl("\t\n"));
    }

    @Test
    public void buildOpenFactsUrl_buildsUrlForEachSiblingHost() {
        assertEquals("https://world.openfoodfacts.org/product/3017620422003",
                UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_FOOD_FACTS, "3017620422003"));
        assertEquals("https://world.openbeautyfacts.org/product/3017620422003",
                UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_BEAUTY_FACTS, "3017620422003"));
        assertEquals("https://world.openproductsfacts.org/product/3017620422003",
                UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_PRODUCTS_FACTS, "3017620422003"));
        assertEquals("https://world.openpetfoodfacts.org/product/3017620422003",
                UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_PET_FOOD_FACTS, "3017620422003"));
    }

    @Test
    public void buildOpenFoodFactsUrl_delegatesToHostVariant() {
        assertEquals(
                UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_FOOD_FACTS, "3017620422003"),
                UiUtils.buildOpenFoodFactsUrl("3017620422003"));
    }

    @Test
    public void buildOpenFactsUrl_trimsAndEncodesBarcode() {
        assertEquals("https://world.openbeautyfacts.org/product/12%2F34",
                UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_BEAUTY_FACTS, " 12/34 "));
        assertEquals("https://world.openproductsfacts.org/product/12%2034",
                UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_PRODUCTS_FACTS, "12 34"));
    }

    @Test
    public void buildOpenFactsUrl_blankOrNullReturnsNull() {
        assertNull(UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_PET_FOOD_FACTS, null));
        assertNull(UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_PET_FOOD_FACTS, ""));
        assertNull(UiUtils.buildOpenFactsUrl(UiUtils.HOST_OPEN_PET_FOOD_FACTS, "   "));
    }
}
