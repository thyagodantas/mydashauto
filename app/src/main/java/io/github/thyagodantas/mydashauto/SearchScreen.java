package io.github.thyagodantas.mydashauto;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.SearchTemplate;
import androidx.car.app.model.Template;
import java.io.IOException;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.json.JSONException;

/** Android Auto's keyboard and voice, with places showing up while typing. */
public class SearchScreen extends PanelScreen implements SearchTemplate.SearchCallback {
    private static final String TAG = "MyDashAuto";

    private final Telemetry telemetry;
    private final boolean star;
    private final BiConsumer<String, List<Place>> show;
    private final Consumer<Place> pick;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable searchLive = this::searchLive;
    private String query;
    private boolean searching;
    private String message = "Digite ou fale o lugar";
    private List<Place> live = List.of();

    /** show takes over the results once the search is confirmed; when null they come up as a list. star offers to save each place. */
    public SearchScreen(CarContext carContext, Telemetry telemetry, boolean star, String initial, BiConsumer<String, List<Place>> show, Consumer<Place> pick) {
        super(carContext);
        this.telemetry = telemetry;
        this.star = star;
        this.show = show;
        this.pick = pick;
        query = initial;
    }

    /** Shows places while typing, once there is a pause; an answer to an older text is dropped. */
    @Override public void onSearchTextChanged(@NonNull String searchText) {
        String text = searchText.trim();
        if (text.isEmpty() || text.equals(query)) return; // the bar is also emptied by Android Auto itself
        query = text;
        main.removeCallbacks(searchLive);
        if (text.length() >= 3) main.postDelayed(searchLive, 350);
    }

    private void searchLive() {
        String text = query;
        new Thread(() -> {
            try {
                List<Place> list = places(text);
                main.post(() -> {
                    if (!text.equals(query) || searching) return;
                    live = list;
                    if (list.isEmpty()) message = "Nada ainda. Continue digitando";
                    invalidate();
                });
            } catch (IOException | JSONException | RuntimeException e) {
                Log.w(TAG, "live search " + e.getClass().getSimpleName());
            }
        }).start();
    }

    private List<Place> places(String text) throws IOException, JSONException {
        return PlaceSearch.places(text, telemetry.snapshot(), Math.min(listLimit(), 15));
    }

    @Override public void onSearchSubmitted(@NonNull String searchText) {
        String text = searchText.trim();
        if (text.isEmpty() || searching) return;
        main.removeCallbacks(searchLive);
        query = text;
        searching = true;
        invalidate();
        new Thread(() -> {
            // Google's geocoder knows house numbers; the OpenStreetMap search knows places by name.
            boolean addressFirst = PlaceSearch.hasDigit(text);
            List<Place> list = List.of();
            int failures = 0;
            for (boolean address : new boolean[]{addressFirst, !addressFirst}) {
                if (!list.isEmpty()) break;
                try {
                    list = address ? PlaceSearch.addresses(getCarContext(), text, telemetry.snapshot()) : places(text);
                } catch (IOException | JSONException | RuntimeException e) {
                    failures++;
                    Log.w(TAG, "search " + e.getClass().getSimpleName());
                }
            }
            List<Place> found = list;
            boolean offline = failures == 2;
            main.post(() -> finish(text, found, offline));
        }).start();
    }

    private void finish(String text, List<Place> found, boolean offline) {
        searching = false;
        if (found.isEmpty()) {
            message = offline ? "Sem conexão para buscar. Tente de novo" : "Não achei \"" + text + "\"";
            invalidate();
            return;
        }
        live = List.of();
        if (show != null) show.accept(text, found);
        else getScreenManager().push(new ResultsScreen(getCarContext(), text, found, telemetry.snapshot(), star, pick));
    }

    @NonNull @Override public Template onGetTemplate() {
        SearchTemplate.Builder t = new SearchTemplate.Builder(this).setHeaderAction(Action.BACK).setSearchHint("Rua, bairro ou lugar").setInitialSearchText(query).setShowKeyboardByDefault(true);
        if (searching) return t.setLoading(true).build();
        ItemList.Builder items = new ItemList.Builder().setNoItemsMessage(message);
        Telemetry.State s = telemetry.snapshot();
        for (Place p : live) items.addItem(placeRow(p, s, star, pick));
        if (live.isEmpty() && s.located()) {
            Place here = new Place("", "", s.latitude(), s.longitude());
            items.addItem(star ? row("Salvar onde estou agora", "", () -> saveAs(here)) : row("Usar onde estou agora", "", () -> pick.accept(here)));
        }
        return t.setItemList(items.build()).build();
    }
}
