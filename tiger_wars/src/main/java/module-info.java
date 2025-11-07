module tigerwars_milestone3 {
    requires javafx.controls;
    requires javafx.graphics;
    requires java.base;
    requires javafx.fxml;

    opens tigerwars_milestone3 to javafx.fxml;
    exports tigerwars_milestone3.net to javafx.graphics;
}
