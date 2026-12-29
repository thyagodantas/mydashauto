package io.github.thyagodantas.mydashauto;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.SearchTemplate;
import androidx.car.app.model.Template;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Asks for the name of a place, suggesting the usual ones that are still free. */
public class NameScreen extends PanelScreen implements SearchTemplate.SearchCallback {
    private final String initial;
    private final Consumer<String> done;

    public NameScreen(CarContext carContext, String initial, Consumer<String> done) {
        super(carContext);
        this.initial = initial;
        this.done = done;
    }

    @Override public void onSearchTextChanged(@NonNull String text) {}

    @Override public void onSearchSubmitted(@NonNull String text) {
        String name = text.trim();
        if (name.length() > 30) name = name.substring(0, 30);
        if (!name.isEmpty()) done.accept(capital(name));
    }

    static String capital(String s) { return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1); }

    @NonNull @Override public Template onGetTemplate() {
        List<String> free = new ArrayList<>(Places.USUAL);
        for (Place p : Places.all(getCarContext())) free.remove(p.name());
        ItemList.Builder items = new ItemList.Builder().setNoItemsMessage("Ex.: Academia, Casa da mãe");
        for (String name : free) items.addItem(row(name, "", () -> done.accept(name)));
        return new SearchTemplate.Builder(this).setHeaderAction(Action.BACK).setSearchHint("Nome do lugar").setInitialSearchText(initial)
            .setShowKeyboardByDefault(true).setItemList(items.build()).build();
    }
}
