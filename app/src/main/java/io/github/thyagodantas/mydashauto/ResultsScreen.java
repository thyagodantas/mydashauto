package io.github.thyagodantas.mydashauto;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Template;
import java.util.List;
import java.util.function.Consumer;

/**
 * Tapping a result goes there; the star next to it saves it under a name.
 * Kept apart from the search because Android Auto empties the search bar; here the title says what was asked for.
 */
public class ResultsScreen extends PanelScreen {
    private final String query;
    private final List<Place> found;
    private final Telemetry.State here;
    private final boolean star;
    private final Consumer<Place> pick;

    public ResultsScreen(CarContext carContext, String query, List<Place> found, Telemetry.State here, boolean star, Consumer<Place> pick) {
        super(carContext);
        this.query = query;
        this.found = found;
        this.here = here;
        this.star = star;
        this.pick = pick;
    }

    @NonNull @Override public Template onGetTemplate() {
        ItemList.Builder items = new ItemList.Builder();
        for (Place p : found) items.addItem(placeRow(p, here, star, pick));
        return new ListTemplate.Builder().setTitle("\"" + query + "\"").setHeaderAction(Action.BACK).setSingleList(items.build()).build();
    }
}
