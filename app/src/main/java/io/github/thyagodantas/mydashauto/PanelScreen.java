package io.github.thyagodantas.mydashauto;

import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.Screen;
import androidx.car.app.constraints.ConstraintManager;
import androidx.car.app.model.Action;
import androidx.car.app.model.CarColor;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.Row;
import androidx.car.app.versioning.CarAppApiLevels;
import androidx.core.graphics.drawable.IconCompat;
import java.util.function.Consumer;

/** What the screens of this app have in common. */
abstract class PanelScreen extends Screen {
    PanelScreen(CarContext carContext) { super(carContext); }

    final void say(String s) { CarToast.makeText(getCarContext(), s, CarToast.LENGTH_LONG).show(); }

    /** How many rows this car accepts in a list. */
    final int listLimit() {
        return getCarContext().getCarService(ConstraintManager.class).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST);
    }

    /** The detail may be empty. */
    static Row row(String title, String detail, Runnable action) {
        Row.Builder row = new Row.Builder().setTitle(title).setOnClickListener(action::run);
        if (!detail.isEmpty()) row.addText(detail);
        return row.build();
    }

    final void go(Place p) {
        Navigator.Result result = Navigator.to(getCarContext(), p.lat(), p.lon());
        if (result != Navigator.Result.FAILED) Trip.start(p.name(), p.lat(), p.lon());
        say(switch (result) {
            case STARTED -> "Rota para " + p.name() + " no " + Navigator.app(getCarContext()).label;
            case WAITING -> "Toque no " + Navigator.app(getCarContext()).label + " na barra para iniciar a rota";
            case FAILED -> "Não consegui abrir o app de mapa";
        });
        getScreenManager().popToRoot();
    }

    /** Ends the route in the map app too; otherwise it would come straight back. */
    final void endRoute() {
        Navigator.App app = Navigator.showing(getCarContext());
        if (app != null) MediaAccess.endRoute(app.pkg);
        Trip.end();
        say("Rota encerrada");
    }

    /** Asks for the name and saves; then back to the list the place was picked from. */
    final void saveAs(Place place) {
        getScreenManager().push(new NameScreen(getCarContext(), "", name -> {
            Places.save(getCarContext(), place.named(name), null);
            say("Salvo como " + name);
            getScreenManager().pop();
            invalidate();
        }));
    }

    /** Searches a new address for a place already saved. Goes back to the menu it came from: the list, or the one drawn on the panel. */
    final void redefine(String name, Telemetry telemetry) {
        getScreenManager().popTo(NavigateScreen.NAME);
        getScreenManager().push(new SearchScreen(getCarContext(), telemetry, false, "", null, place -> {
            Places.save(getCarContext(), place.named(name), null);
            say("Endereço de " + name + " atualizado");
            getScreenManager().popTo(NavigateScreen.NAME);
        }));
    }

    /** A search result, with a star to save it when asked for and when the car allows two actions in a row. */
    final Row placeRow(Place p, Telemetry.State here, boolean star, Consumer<Place> pick) {
        Row.Builder row = new Row.Builder().setTitle(p.name()).setOnClickListener(() -> pick.accept(p));
        String detail = p.detail(here);
        if (!detail.isEmpty()) row.addText(detail);
        if (star && getCarContext().getCarAppApiLevel() >= CarAppApiLevels.LEVEL_6) {
            Place known = null;
            for (Place saved : Places.all(getCarContext())) if (known == null && saved.sameSpot(p)) known = saved;
            String name = known == null ? null : known.name();
            CarIcon icon = new CarIcon.Builder(IconCompat.createWithResource(getCarContext(), name != null ? R.drawable.ic_star : R.drawable.ic_star_outline)).setTint(CarColor.YELLOW).build();
            row.addAction(new Action.Builder().setIcon(icon).setOnClickListener(() -> {
                if (name != null) say("Já salvo como " + name);
                else saveAs(p);
            }).build());
        }
        return row.build();
    }
}
