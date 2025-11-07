package tigerwars_milestone3.net;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javafx.animation.AnimationTimer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

public class GameClient extends Application {


    // ENSURE CONSISTENCY BETWEEN CLIENT AND SERVER
    private static final double MAP_WIDTH = 2000;
    private static final double MAP_HEIGHT = 2000;


    // scene made global to allow function scope to access it
    private Scene scene;


    // server connection stuff
    private static final String SERVER_IP = "localhost";
    private static final int PORT = 5555;

    //a unique ID for each player (may need for sth in future)
    private String playerId = UUID.randomUUID().toString();
    // lmao i logged this its such overkill but its funny

    // Streams to send / recieve serialised msgs (in this case playerstates) as suggested by prof.
    private ObjectOutputStream out;
    private ObjectInputStream in;


    // Map to track the id and image for each player
    private Map<String, ImageView> playerImages = new HashMap<>();
    private Image playerImage;
    private Image wanderingAiImage;
    private Image aggressiveAiImage;
    // perhaps bad naming convention 

    // map to track foods
    private Map<Integer, ImageView> foodItems = new HashMap<>();
    private Image foodImage; // the food image will be loaded in start()


    // current velocity (updated by key handlers)
    private int vx = 0;
    private int vy = 0;

    // Image paths because im getting annoyed writing them over and over
    //private String bgImage = getClass().getResource("/images/background.jpg").toExternalForm();

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        try {
            //establish connection
            Socket socket = new Socket(SERVER_IP, PORT);
            out = new ObjectOutputStream(socket.getOutputStream());
            in = new ObjectInputStream(socket.getInputStream());


            //set up javaFX scene graph 
            Pane root = new Pane();
            // background
            Image backgroundImage = new Image(getClass().getResource("/images/background.png").toExternalForm());
            ImageView backgroundImageView = new ImageView(backgroundImage);

            // background image properties
            backgroundImageView.setFitWidth(MAP_WIDTH);
            backgroundImageView.setFitHeight(MAP_HEIGHT);
            backgroundImageView.setPreserveRatio(false);
            // makes it as big as the map and stretches it
            backgroundImageView.setX(0);
            backgroundImageView.setY(0);
            root.getChildren().add(0,backgroundImageView);
            // the zero makes it add as first



            // (DEBUG FOR BACKGROUND )
            // if (backgroundImage.isError()) {
            //     System.out.println("error loading background");
            // } else{
            //     System.out.println("Background should be in");
            // }


            scene = new Scene(root, 800, 600);
            stage.setScene(scene);
            stage.show();
            
            // barriers
            // create Barriers (do it immediately to avoid potential issues)
            Rectangle topBarrier = new Rectangle(0,0,MAP_WIDTH, 10);
            Rectangle bottomBarrier = new Rectangle(0,MAP_HEIGHT - 10, MAP_WIDTH, 10);
            Rectangle leftBarrier = new Rectangle(0,0,10,MAP_HEIGHT);
            Rectangle rightBarrier = new Rectangle(MAP_WIDTH - 10, 0, 10, MAP_HEIGHT);

            // colours for barriers
            topBarrier.setFill(Color.BLACK);
            bottomBarrier.setFill(Color.BLACK);
            leftBarrier.setFill(Color.BLACK);
            rightBarrier.setFill(Color.BLACK);

            root.getChildren().addAll(topBarrier, bottomBarrier, leftBarrier, rightBarrier);



            // load foodimage
            foodImage = new Image(getClass().getResource("/images/food.png").toExternalForm());
            if (foodImage.isError()) {
                System.out.println("ERROR LOADING FOOD IMAGE");
            }

            // load playerImage
            playerImage = new Image(getClass().getResource("/images/player.png").toExternalForm());

            //load ai image
            wanderingAiImage = new Image(getClass().getResource("/images/wanderer.png").toExternalForm());
            aggressiveAiImage = new Image(getClass().getResource("/images/enemy.png").toExternalForm());
            // starts a timer to send our velocity to the server (currently 30 times / sec)
            AnimationTimer sendLoop = new AnimationTimer() {
                private long last = 0;
                @Override
                public void handle(long now) {
                    if (now - last < 33_000_000) return;  // ~30 FPS
                    last = now;
                    sendInput(vx, vy);
                }
            };
            sendLoop.start();

            // key press handlers
            scene.setOnKeyPressed(event -> {
                
                switch (event.getCode()) {
                    case UP:
                     vy = -5;
                     break;

                    case DOWN :
                     vy = 5;
                     break;
                    case LEFT :
                     vx = -5;
                     break;
                    case RIGHT :
                     vx = 5;
                     break;
                }
                sendInput(vx, vy);
            });
            // key release handlers
            scene.setOnKeyReleased(event -> {
                switch (event.getCode()) {
                    case UP: case DOWN:
                        vy = 0; 
                        break;
                
                    case LEFT: case RIGHT:
                        vx = 0;
                        break;
                }


            });
            // This is a thread that will constantly listen for game state updates
            new Thread(() -> {
                try {
                    while (true) {
                        // the below method (in.readobject) is a blocking method; it will stop until server sends gamestate
                        GameStateMessage state = (GameStateMessage) in.readObject();
                        // updates the UI in the javaFX thread
                        Platform.runLater(() -> updatePlayers(root, state.players, state.foodItems));
                    }
                } catch (Exception e) {
                    
                    e.printStackTrace(); // connection lost
                }
            }).start();
        } catch (IOException e) {
            
            e.printStackTrace(); // cant find server
        }
        

    }

    // sends the player's velocity to the server
    private void sendInput(int vx, int vy) {
        try {
            out.writeObject(new InputMessage(playerId, vx, vy));
            /*The above method creates a new InputMessage which holds
             * playerid, velocityx and velocityy
             * writeobject() called on outputstream (out) to turn it into bytes
             * which can be flushed to the server via socket
             * this saves having to piss about converting messages like in pong
             */
            out.flush();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // debug ver
    // private void updatePlayers(Pane root, List<PlayerState> players) {
    //     // 1) Clear out everything
    //     root.getChildren().clear();
        
    //     // 2) For each player in the state, draw a new circle at its coords
    //     for (PlayerState p : players) {
    //         Circle c = new Circle(10);
    //         c.setCenterX(p.x);
    //         c.setCenterY(p.y);
    //         root.getChildren().add(c);
            
    //         // debug print so you can see in the console:
    //         System.out.printf("Client drawing %s at (%.1f, %.1f)%n",
    //                            p.playerId, p.x, p.y);
    //     }
    // }


    /*
     * updates the on screen circles to match the list of playerstate objects
     * 
     */

    // Corrected updatePlayers method
    private void updatePlayers(Pane root, List<PlayerState> players, List<FoodState> foodList) {

        playerImages.keySet().removeIf(id -> {
            boolean exists = players.stream().anyMatch(p -> p.playerId.equals(id));
            if (!exists) {
                // Remove from the scene graph as well
                ImageView removedImage = playerImages.get(id);
                if (removedImage != null) {
                    // Also remove the size label associated with this image
                    Label label = (Label) removedImage.getUserData();
                    if (label != null) {
                        Platform.runLater(() -> root.getChildren().remove(label));
                    }
                    Platform.runLater(() -> root.getChildren().remove(removedImage));
                }
            }
            return !exists;
        });
     // STOLEN FROM THE INTERNET - without this, the dead ai's still appear on screen

    // Draw players
    for (PlayerState player : players) {
        // Get or create the image for this player
        ImageView playerImageView = playerImages.computeIfAbsent(player.playerId, id -> { // computeIFAbscent() - if the player in the list isnt here already, creates a new one - this allows for multiple clients to connect mid game
            ImageView newPlayer;
            Label sizeLabel;

            /*
             * AI are treat as players, this is a much easier way; as far as the view is concerned the only difference is image
             *  the code below will apply the ai skin to ai characters and player to player
             * ENSURE ALL AI HAVE ID AI: + number
             * 
             */
            if(id.startsWith("AI: ")){ // ok yeah theres some redundancy here wanna fight about it?
                switch (player.type) {
                    case WANDERING:
                        newPlayer = new ImageView(wanderingAiImage);
                        newPlayer.setFitWidth(75);
                        newPlayer.setFitHeight(50);
                        root.getChildren().add(newPlayer);
                        sizeLabel = new Label(String.valueOf((int) player.size));
                        root.getChildren().add(sizeLabel);
                        newPlayer.setUserData(sizeLabel);
                        break;
                    case AGGRESSIVE:
                        newPlayer = new ImageView(aggressiveAiImage);
                        newPlayer.setFitWidth(85);
                        newPlayer.setFitHeight(60);
                        root.getChildren().add(newPlayer);
                        sizeLabel = new Label(String.valueOf((int) player.size)); // Assign here
                        root.getChildren().add(sizeLabel);
                        newPlayer.setUserData(sizeLabel);
                        break; // i spent 25 minutes debugging why the hell the aggressive ai trigger the default case, it was because i forgot to include break;

                    default:
                    System.out.println("An ai spawned with an invalid type, so was spawned as wanderer (bhavior may vary)");
                    newPlayer = new ImageView(wanderingAiImage);
                        break;
                }

            } else{
                newPlayer = new ImageView(playerImage); // new player
                newPlayer.setFitWidth(75);
                newPlayer.setFitHeight(50);
                root.getChildren().add(newPlayer);  // Add to the pane so it may appear on screen
                sizeLabel = new Label(String.valueOf((int) player.size));
                root.getChildren().add(sizeLabel);
                newPlayer.setUserData(sizeLabel);
            }
            return newPlayer; // return it to store it in the map
        });

        // updates size label
        Label sizeLabel = (Label) playerImageView.getUserData();
        if (sizeLabel != null) {
            sizeLabel.setText(String.valueOf((int) player.size));
            sizeLabel.setLayoutX(player.x - playerImageView.getFitWidth() / 2);
            sizeLabel.setLayoutY(player.y + playerImageView.getFitHeight() / 2);  // Just below the image
        }

        // Update the position of the existing player
        playerImageView.setX(player.x - playerImageView.getFitWidth());
        playerImageView.setY(player.y - playerImageView.getFitHeight());

        // Camera follow logic - stolen from GAME2DSTARTER thanks Mutka
        if (player.playerId.equals(playerId)) { 
            // without this if statement the camera will always follow player 1

            double offsetX = Math.min(Math.max(player.x - scene.getWidth() / 2, 0), MAP_WIDTH - scene.getWidth()); // altered now player is an image
            double offsetY = Math.min(Math.max(player.y - scene.getHeight() / 2, 0), MAP_HEIGHT - scene.getHeight());
            root.setTranslateX(-offsetX);
            root.setTranslateY(-offsetY);
            
        }




        // Prevent player from moving beyond the borders
        //========= THIS DOES NOT WORK - FIXED BY MOVING TO SERVER SIDE =======
        // ===== REMINDER - COLLISION PHYSICS ON CLIENT SIDE ARE POTENTIALLY NULLED BY SERVER
        // if (player.x < 0) {
        //     player.x = 0;
        //     vx = 0;
        //     System.out.println("reached left edge, player pos: " + player.x);
        // }

        // if (player.x > MAP_WIDTH) {
        //     player.x = MAP_WIDTH;
        //     vx = 0;
        //     System.out.println("reached right edge: " + player.x);
        // }

        // if (player.y < 0) {
        //     player.y = 0;
        //     vy = 0;
        //     System.out.println("reached top edge: " + player.y);
        // }

        // if (player.y > MAP_HEIGHT) {
        //     player.y = MAP_HEIGHT;
        //     System.out.println("reached bottom edge: " + player.y);
        //     vy = 0;
        // }

        /*
         * i spent 10 mins thinking that the collison was broken because 
         * i wrote my debug statements like this causing it to keep logging
         * 
         * 
         *   if (player.x < 0) player.x = 0; System.out.println("reached edge");
         *   
         */


    }

    // Draw the food items as images
    int index = 0;
    for (FoodState food : foodList) {
        ImageView foodImageView = foodItems.computeIfAbsent(index, id -> {
            ImageView newFood = new ImageView(foodImage);
            newFood.setFitWidth(10);
            newFood.setFitHeight(10); // very small at 10
            root.getChildren().add(newFood);
           // System.out.println("food spawned at X: " + food.x + " Y: " + food.y); 
           // optional debug prints for food spawn
            return newFood;
        });
        foodImageView.setX(food.x);
        foodImageView.setY(food.y);
        index++;
    }

   
}

public void die(){
    
}


    
}
