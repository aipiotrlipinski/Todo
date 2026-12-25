package pl.lipinski.plan;

import android.net.Uri;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.android.gms.wearable.CapabilityClient;
import com.google.android.gms.wearable.DataClient;
import com.google.android.gms.wearable.DataEvent;
import com.google.android.gms.wearable.DataEventBuffer;
import com.google.android.gms.wearable.DataItem;
import com.google.android.gms.wearable.DataMapItem;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.PutDataMapRequest;
import com.google.android.gms.wearable.Wearable;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Link with the watch app (android/wear) through the Wear OS Data Layer.
 * /plan/snapshot — the coming days, written here; /plan/actions/… — ticks made on the watch, deleted here once applied.
 * Everything fails quietly on a phone without a watch.
 */
@CapacitorPlugin(name = "PlanWatch")
public class PlanWatchPlugin extends Plugin implements DataClient.OnDataChangedListener {
    private static final Uri ACTIONS = Uri.parse("wear://*/plan/actions/");
    private DataClient data;

    @Override
    public void load() {
        data = Wearable.getDataClient(getContext());
        data.addListener(this, ACTIONS, DataClient.FILTER_PREFIX).addOnFailureListener(e -> {});
    }

    /** Coming back to the app: take over whatever was ticked on the watch meanwhile. */
    @Override
    protected void handleOnResume() {
        notifyListeners("actions", new JSObject());
    }

    @Override
    protected void handleOnDestroy() {
        if (data != null) data.removeListener(this).addOnFailureListener(e -> {});
    }

    @Override
    public void onDataChanged(DataEventBuffer events) {
        for (DataEvent e : events) {
            if (e.getType() == DataEvent.TYPE_CHANGED) {
                notifyListeners("actions", new JSObject());
                return;
            }
        }
    }

    @PluginMethod
    public void send(PluginCall call) {
        PutDataMapRequest req = PutDataMapRequest.create("/plan/snapshot");
        req.getDataMap().putString("json", call.getString("json", "{}"));
        data.putDataItem(req.asPutDataRequest().setUrgent())
            .addOnSuccessListener(i -> call.resolve())
            .addOnFailureListener(e -> call.reject(String.valueOf(e.getMessage())));
    }

    @PluginMethod
    public void pending(PluginCall call) {
        data.getDataItems(ACTIONS, DataClient.FILTER_PREFIX)
            .addOnSuccessListener(buffer -> {
                JSArray items = new JSArray();
                for (DataItem item : buffer) {
                    JSObject o = new JSObject();
                    o.put("uri", item.getUri().toString());
                    o.put("json", DataMapItem.fromDataItem(item).getDataMap().getString("json", ""));
                    items.put(o);
                }
                buffer.release();
                JSObject res = new JSObject();
                res.put("items", items);
                call.resolve(res);
            })
            .addOnFailureListener(e -> call.reject(String.valueOf(e.getMessage())));
    }

    /** Removes applied actions, unless the watch changed one in the meantime. */
    @PluginMethod
    public void ack(PluginCall call) {
        JSArray items = call.getArray("items", new JSArray());
        for (int i = 0; i < items.length(); i++) {
            try {
                JSONObject o = items.getJSONObject(i);
                Uri uri = Uri.parse(o.getString("uri"));
                String applied = o.getString("json");
                data.getDataItem(uri).addOnSuccessListener(item -> {
                    if (item == null) return;
                    String now = DataMapItem.fromDataItem(item).getDataMap().getString("json", "");
                    if (now.equals(applied)) data.deleteDataItems(uri);
                    else notifyListeners("actions", new JSObject());
                });
            } catch (JSONException ignored) {
                // malformed entry: leave it
            }
        }
        call.resolve();
    }

    @PluginMethod
    public void status(PluginCall call) {
        Wearable.getNodeClient(getContext()).getConnectedNodes()
            .addOnSuccessListener(nodes -> {
                String name = nodes.isEmpty() ? "" : nodes.get(0).getDisplayName();
                Wearable.getCapabilityClient(getContext()).getCapability("plan_watch_app", CapabilityClient.FILTER_ALL)
                    .addOnSuccessListener(info -> {
                        String withApp = name;
                        for (Node n : info.getNodes()) withApp = n.getDisplayName();
                        call.resolve(status(!nodes.isEmpty(), withApp, !info.getNodes().isEmpty()));
                    })
                    .addOnFailureListener(e -> call.resolve(status(!nodes.isEmpty(), name, false)));
            })
            .addOnFailureListener(e -> call.reject(String.valueOf(e.getMessage())));
    }

    private static JSObject status(boolean connected, String name, boolean installed) {
        JSObject o = new JSObject();
        o.put("connected", connected);
        o.put("name", name);
        o.put("installed", installed);
        return o;
    }
}
