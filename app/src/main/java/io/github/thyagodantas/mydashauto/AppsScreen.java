package io.github.thyagodantas.mydashauto;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.model.Action;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Template;
import java.util.function.Consumer;

/** The dock as a list, for cars that do not forward taps on the drawing. */
public class AppsScreen extends PanelScreen {
    private final Consumer<Dashboard.Button> run;

    public AppsScreen(CarContext carContext, Consumer<Dashboard.Button> run) {
        super(carContext);
        this.run = run;
    }

    @NonNull @Override public Template onGetTemplate() {
        ItemList.Builder items = new ItemList.Builder();
        for (Dashboard.Button b : Dashboard.dock(getCarContext())) {
            if (b == Dashboard.Button.RESET) continue;
            items.addItem(row(b.label, "", () -> {
                getScreenManager().pop();
                run.accept(b);
            }));
        }
        return new ListTemplate.Builder().setTitle("Apps").setHeaderAction(Action.BACK).setSingleList(items.build()).build();
    }
}
