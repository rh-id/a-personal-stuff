package m.co.rh.id.a_personal_stuff.app.workmanager;

public class WorkManagerConstants {
    public static final String UNIQUE_WORK_INVENTORY_ALERT_DIGEST = "UNIQUE_WORK_INVENTORY_ALERT_DIGEST";
    public static final String UNIQUE_WORK_AUTO_BACKUP = "UNIQUE_WORK_AUTO_BACKUP";
    /** One-shot widget renders (onUpdate / screen-off / unlock / data change debounces). */
    public static final String UNIQUE_WORK_WIDGET_RENDER = "UNIQUE_WORK_WIDGET_RENDER";
    /** ~6h safety-net periodic widget refresh (a distinct name from the one-shot scope). */
    public static final String UNIQUE_WORK_WIDGET_PERIODIC_RENDER = "UNIQUE_WORK_WIDGET_PERIODIC_RENDER";

    private WorkManagerConstants() {
    }
}
