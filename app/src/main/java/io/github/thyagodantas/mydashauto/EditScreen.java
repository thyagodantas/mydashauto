package io.github.thyagodantas.mydashauto;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Template;
import java.util.List;
import java.util.function.Consumer;

/** The saved places, to pick one to change. */
public class EditScreen extends PanelScreen {
    private final Consumer<String> define;

    /** define looks for a new address for the place with that name. */
    public EditScreen(CarContext carContext, Consumer<String> define) {
        super(carContext);
        this.define = define;
    }

    @NonNull @Override public Template onGetTemplate() {
        List<Place> places = Places.all(getCarContext());
        ItemList.Builder items = new ItemList.Builder().setNoItemsMessage("Nenhum lugar salvo");
        for (Place p : places.subList(0, Math.min(listLimit(), places.size()))) {
            items.addItem(row(p.name(), p.address(), () -> getScreenManager().push(new EditPlaceScreen(getCarContext(), p, define))));
        }
        return new ListTemplate.Builder().setTitle("Editar lugares").setHeaderAction(Action.BACK).setSingleList(items.build()).build();
    }
}
