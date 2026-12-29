package io.github.thyagodantas.mydashauto;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Template;
import java.util.function.Consumer;

/** Renames, moves or removes one saved place. */
public class EditPlaceScreen extends PanelScreen {
    private final Place place;
    private final Consumer<String> define;

    public EditPlaceScreen(CarContext carContext, Place place, Consumer<String> define) {
        super(carContext);
        this.place = place;
        this.define = define;
    }

    @NonNull @Override public Template onGetTemplate() {
        ItemList items = new ItemList.Builder()
            .addItem(row("Mudar nome", "", () -> getScreenManager().push(new NameScreen(getCarContext(), place.name(), this::rename))))
            .addItem(row("Mudar endereço", "", () -> define.accept(place.name())))
            .addItem(row("Apagar", "", this::remove))
            .build();
        return new ListTemplate.Builder().setTitle(place.name()).setHeaderAction(Action.BACK).setSingleList(items).build();
    }

    private void rename(String name) {
        Places.save(getCarContext(), place.named(name), place.name());
        say("Agora é " + name);
        getScreenManager().popTo(NavigateScreen.NAME);
    }

    private void remove() {
        Places.remove(getCarContext(), place.name());
        say(place.name() + " apagado");
        getScreenManager().popTo(NavigateScreen.NAME);
    }
}
