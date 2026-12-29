package io.github.thyagodantas.mydashauto;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.ItemList;
import androidx.car.app.model.ListTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import java.util.ArrayList;
import java.util.List;

/**
 * The "Navegar" menu as an ordinary list, for cars that do not forward taps on the drawing.
 * Android Auto allows few screens in a row, so every path from here is at most three deep: search, results, name.
 */
public class NavigateScreen extends PanelScreen {
    public static final String NAME = "navigate";
    private final Telemetry telemetry;

    public NavigateScreen(CarContext carContext, Telemetry telemetry) {
        super(carContext);
        this.telemetry = telemetry;
        setMarker(NAME);
    }

    @NonNull @Override public Template onGetTemplate() {
        CarContext context = getCarContext();
        List<Place> places = Places.all(context);
        Navigator.App app = Navigator.app(context);
        int limit = listLimit();
        List<Row> rows = new ArrayList<>();
        if (Navigator.routing()) {
            Navigator.App showing = Navigator.showing(context);
            rows.add(row("Encerrar rota", showing == null ? "" : "Também no " + showing.label, () -> {
                endRoute();
                getScreenManager().popToRoot();
            }));
        }
        rows.add(row("Buscar endereço", "", () -> getScreenManager().push(new SearchScreen(context, telemetry, true, "", null, this::go))));
        for (Place p : places) if (rows.size() < limit - 1) rows.add(row(p.name(), p.address(), () -> go(p))); // "Editar" must fit too
        if (!places.isEmpty()) rows.add(row("Editar lugares", "", () -> getScreenManager().push(new EditScreen(context, name -> redefine(name, telemetry)))));

        ItemList.Builder items = new ItemList.Builder();
        for (Row row : rows.subList(0, Math.min(limit, rows.size()))) items.addItem(row);
        ListTemplate.Builder t = new ListTemplate.Builder().setTitle("Navegar").setHeaderAction(Action.BACK).setSingleList(items.build());
        if (app != null) {
            t.setActionStrip(new ActionStrip.Builder().addAction(new Action.Builder().setTitle("Usando " + app.label).setOnClickListener(() -> switchApp(app)).build()).build());
        }
        return t.build();
    }

    private void switchApp(Navigator.App app) {
        for (Navigator.App other : Navigator.installed(getCarContext())) {
            if (other == app) continue;
            Navigator.use(getCarContext(), other);
            invalidate();
            say("Rotas agora abrem no " + other.label);
            return;
        }
        say("Só o " + app.label + " está instalado");
    }
}
