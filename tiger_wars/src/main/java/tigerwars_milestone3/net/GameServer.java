package tigerwars_milestone3.net;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class GameServer {


    // ENSURE CONSISTENCY BETWEEN CLIENT AND SERVER FILES
    private static final double MAP_WIDTH = 2000;
    private static final double MAP_HEIGHT = 2000;


    // port the server listens on
    private static final int PORT = 5555;

    // Thread safe map holding playerID and playerState
    private Map<String, PlayerState> players = new ConcurrentHashMap<>();


    // list of all connected client handlers
    private List<ClientHandler> clients = new ArrayList<>();

    // list of active foods
    private List<FoodState> foodItems = new CopyOnWriteArrayList<>(); // array list isnt thread safe and is causing crashes
    // copyonwrite is a thread safe version that creates a new array list copy for each modification, allowing iterating and altering

    private List<AICharacter> aICharacters = new CopyOnWriteArrayList<>();


    public static void main(String[] args) {
        new GameServer().start();
    }

    public void start() {
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("Server started on port " + PORT);

            // game init stuff
            initialiseFood();

             // Game update loop
            Executors.newSingleThreadScheduledExecutor().scheduleAtFixedRate(this::updateGameState, 0, 50, TimeUnit.MILLISECONDS);
            /*
             * I stole this off the internet; basically it is just the game loop; 
             * it reads all the gamestates and updates at fixed intervals
             * (50ms currently, maybe overkill?)  
             * but it creates a single Thread to do so; much nicer than using a loop like before
             */


            // Main server loop to accept connections forever

            for (int i = 0; i < 10; i++) {
                spawnWanderingAi();
            }

            for (int i = 0; i < 5; i++) {
                spawnAggressiveAi();
            }

            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("New client connected: " + clientSocket.getInetAddress());

                // Create a handler for the new client
                ClientHandler clientHandler = new ClientHandler(clientSocket);
                clients.add(clientHandler);

                // Run the handler in a new thread
                new Thread(clientHandler).start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void updateGameState(){
        for (AICharacter aiCharacter : aICharacters) {
            aiCharacter.move();
        }

        // collisons check
        for (PlayerState player : players.values()) {
            checkFoodCollisions(player); // why i didnt put the loop in the function itself idk but who can be bothered changing that now
        }

        // collision check
        checkPlayerAICollisions();

        // collision check
        checkAIAICollisions();

        //collision check
        checkPlayerPlayerCollisions();

        //handles movement
        sendGameStateToAll();
    }

    /*
     * 
     * serialise and send all playerstates, to all players
     */

    private void sendGameStateToAll() {
        // whenever any new thing is added, need a list of their states
        // however i think treating AI as a player is easier
        List<PlayerState> playerstates = new ArrayList<>(players.values());
        List<FoodState> foodStates = new ArrayList<>(foodItems);

        for(AICharacter ai: aICharacters){
            playerstates.add(new PlayerState(ai.getId(), ai.getX(), ai.getY(), ai.getSize(), ai.getType()));
        }

        // prepare message of all players
        GameStateMessage message = new GameStateMessage(playerstates, foodStates);
        // send it to each client
        for (ClientHandler client : clients) {
            client.sendMessage(message);
        }
    }

    // Inner class to handle each client in a seperate thread - handles the connection of 1 client per thread
    private class ClientHandler implements Runnable {
        private Socket socket;
        private ObjectOutputStream out;
        private ObjectInputStream in;
        private String playerId;

        public ClientHandler(Socket socket) {
            this.socket = socket;
        }

        public void run() {
            try {
                // wrapping socket streams to enable object serialisation
                out = new ObjectOutputStream(socket.getOutputStream());
                in = new ObjectInputStream(socket.getInputStream());


                // constantly read Input message objects from this client
                while (true) {
                    InputMessage input = (InputMessage) in.readObject();
                    playerId = input.playerId;
                    // spawn at the center


                    final double startX = 800/2.0;
                    final double startY = 600/2.0;

                    players.putIfAbsent(playerId, new PlayerState(playerId, startX, startY, 20, CharacterType.PLAYER));
                    PlayerState player = players.get(playerId);

                    // apply the movement the client sends
                    player.x += input.velocityX;
                    player.y += input.velocityY;


                    // prevent player from moving beyond the borders:
                    if (player.x < 0) {
                        player.x = 0;
                        //System.out.println(player.playerId + " Reached left edge at x: " + player.x);
                    }
                    if (player.x > MAP_WIDTH) {
                        player.x = MAP_WIDTH;
                       // System.out.println("Reached right edge at x: " + player.x);
                    }
                    if (player.y < 0) {
                        player.y = 0;
                        //System.out.println("Reached top edge at y: " + player.y);
                    }
                    if (player.y > MAP_HEIGHT) {
                        player.y = MAP_HEIGHT;
                       // System.out.println("Reached bottom edge at y: " + player.y);
                    }
                    
                }
            } catch (Exception e) {
                System.out.println("Client disconnected: " + playerId);
            }
        }


        /*
         * Send a full gamestate message to the client
         * "reset is called to clear javas serialisation" i dont know why but it fixed it, and it wont work without it, i dont care to question it at this moment
         */
        void sendMessage(GameStateMessage message) {
            try {
                out.reset();                // <- clear the serialization cache the game wont work without this
                out.writeObject(message);   // now writes full object data every time
                out.flush();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        
    }

    // ========================== GAME METHODS

    /*
     * this is where things like spawning foods, and enemies will go 
     *
     */

    private void spawnFood(){
    double x = Math.random() * MAP_WIDTH;  // random spawn somewhere in the map
    double y = Math.random() * MAP_HEIGHT;
    foodItems.add(new FoodState(x, y));
    // System.out.println("food spawned at X: " + x + " Y: " + y);
    //optional debug statement for spawning food
    }

    private void initialiseFood(){
        System.out.println("initialising food");
        for (int i = 0; i < 10; i++) {
            spawnFood();
        }
    }

    private int AIIndex = 1; // maybe wont do it like this in future
    private void spawnWanderingAi(){
        String id = "AI: " + AIIndex;
        double x = Math.random() * MAP_WIDTH;
        double y = Math.random() * MAP_HEIGHT;
        double size = 20;
        WanderingAi ai = new WanderingAi(id, x, y, size);
        aICharacters.add(ai);
        
        System.out.println("AI spawned with type: " + ai.getType());        
        AIIndex++;
    }

    private void spawnAggressiveAi(){
        String id = "AI: " + AIIndex;
        double x = Math.random() * MAP_WIDTH;
        double y = Math.random() * MAP_HEIGHT;
        double size = 20 + (Math.random() * 30);
        AggressiveAi ai = new AggressiveAi(id, x, y, size);
        aICharacters.add(ai);
        System.out.println("AI spawned with type: " + ai.getType());
        
        AIIndex++;
    }

    private static final double FOOD_SIZE = 10;   // 10 px sprite -> radius = 5

    private void checkFoodCollisions(PlayerState player) {
        
        Iterator<FoodState> it = foodItems.iterator();
        while (it.hasNext()) {
            FoodState food = it.next();
    
            // Assuming image sizes for collision detection
            double playerWidth = 75;  // Image width of player sprite
            double playerHeight = 50; // Image height of player sprite
            double foodWidth = 10;    // Image width of food sprite
            double foodHeight = 10;   // Image height of food sprite
    
            // Calculate centers
            double playerCenterX = player.x + playerWidth / 2.0;
            double playerCenterY = player.y + playerHeight / 2.0;
            double foodCenterX = food.x + foodWidth / 2.0;
            double foodCenterY = food.y + foodHeight / 2.0;
    
            // Calculate distance between centers
            double distance = Math.hypot(playerCenterX - foodCenterX, playerCenterY - foodCenterY);
    
            // Calculate collision distance as the sum of half-widths and half-heights
            double collisionDistance = (playerWidth / 2.0) + (foodWidth / 2.0);
    
            if (distance < collisionDistance) {
                //System.out.println("Player " + player.playerId + " ate food");
    
                player.grow();           // Make the player bigger
                foodItems.remove(food);  // Remove that food
                spawnFood();             // Respawn a new food item
            }
        }

        // THE BELOW VERSION IS DEFECTIVE DUE TO PLAYER SIZE

        // Iterator<FoodState> it = foodItems.iterator();
        // while (it.hasNext()) {
        //     FoodState food = it.next();
    
        //     // centres: food centre is (food.x + 5 , food.y + 5)
        //     double dx = player.x - (food.x + FOOD_SIZE / 2.0);
        //     double dy = player.y - (food.y + FOOD_SIZE / 2.0);
        //     double dist = Math.hypot(dx, dy);
    
        //     // player radius = player.size / 2   , food radius = 5
        //     double collisionDist = player.size / 2.0 + FOOD_SIZE / 2.0;
    
        //     if (dist < collisionDist) { // this crashes the game
        //         System.out.println("Player " + player.playerId + " ate food");
        
        //     player.grow();          // make the player bigger
        //     foodItems.remove(food);           // remove that food
        //     spawnFood();            // optionally respawn one
                
                
            
        //     }  
        // }
    }


    /*
     * collision stuff - most of these are basically the exact same so i just copy paste em, im aware of the redundancy but whatever
     * 
     * 
     */
    private void checkPlayerPlayerCollisions() {
        List<PlayerState> playerList = new ArrayList<>(players.values());
    
        for (int i = 0; i < playerList.size(); i++) {
            PlayerState player1 = playerList.get(i);
    
            for (int j = i + 1; j < playerList.size(); j++) {
                PlayerState player2 = playerList.get(j);
    
                // Assuming image sizes for collision detection - similar size for both
                double playerWidth = 75;
                double playerHeight = 50;
    
                // Calculate centers
                double player1CenterX = player1.x + playerWidth / 2.0;
                double player1CenterY = player1.y + playerHeight / 2.0;
                double player2CenterX = player2.x + playerWidth / 2.0;
                double player2CenterY = player2.y + playerHeight / 2.0;
    
                // Calculate distance between centers
                double distance = Math.hypot(player1CenterX - player2CenterX, player1CenterY - player2CenterY);
    
                // Calculate collision distance as the sum of half-widths and half-heights
                double collisionDistance = (playerWidth / 2.0) + (playerWidth / 2.0);
    
                if (distance < collisionDistance) {
                    handlePlayerPlayerCollision(player1, player2);
                }
            }
        }
    }

    private void checkPlayerAICollisions() {
        for (PlayerState player : players.values()) {
            for (AICharacter ai : aICharacters) {
                // Assuming image sizes for collision detection - for now we will keep em constant
                double playerWidth = 75;  // Image width of player sprite
                double playerHeight = 50; // Image height of player sprite
                double aiWidth = 75;      // Image width of AI sprite
                double aiHeight = 50;     // Image height of AI sprite
    
                // Calculate centers
                double playerCenterX = player.x + playerWidth / 2.0;
                double playerCenterY = player.y + playerHeight / 2.0;
                double aiCenterX = ai.getX() + aiWidth / 2.0;
                double aiCenterY = ai.getY() + aiHeight / 2.0;
    
                // Calculate distance between centers
                double distance = Math.hypot(playerCenterX - aiCenterX, playerCenterY - aiCenterY);
    
                // Calculate collision distance as the sum of half-widths and half-heights
                double collisionDistance = (playerWidth / 2.0) + (aiWidth / 2.0);
    
                if (distance < collisionDistance) {
                    handleCollision(ai, player);
                }
            }
        }
    }

    private void checkAIAICollisions() {
        for (int i = 0; i < aICharacters.size(); i++) {
            AICharacter ai1 = aICharacters.get(i);
    
            for (int j = i + 1; j < aICharacters.size(); j++) {
                AICharacter ai2 = aICharacters.get(j);
    
                // Assuming image sizes for collision detection - using similar size for both
                double width = 75;
                double height = 50;
    
                // Calculate centers
                double ai1CenterX = ai1.getX() + width / 2.0;
                double ai1CenterY = ai1.getY() + height / 2.0;
                double ai2CenterX = ai2.getX() + width / 2.0;
                double ai2CenterY = ai2.getY() + height / 2.0;
    
                // Calculate distance between centers
                double distance = Math.hypot(ai1CenterX - ai2CenterX, ai1CenterY - ai2CenterY);
    
                // Calculate collision distance as the sum of half-widths and half-heights
                double collisionDistance = (width / 2.0) + (height / 2.0);
    
                if (distance < collisionDistance) {
                    handleAIAICollision(ai1, ai2);
                }
            }
        }
    }
    
    
    private void handlePlayerPlayerCollision(PlayerState player1, PlayerState player2) {
        if (player1.size > player2.size) {
            System.out.println(player1.playerId + " ate " + player2.playerId);
            player1.grow();
            player2.die();  // Trigger death for player 2
        } else if (player1.size < player2.size) {
            System.out.println(player2.playerId + " ate " + player1.playerId);
            player2.grow();
            player1.die();  // Trigger death for player 1
        } else {
            // If they are the same size, they just bounce off each other i cant think of anything else
            System.out.println(player1.playerId + " and " + player2.playerId + " bounced off each other.");
            
        }
    }


    private void handleCollision(AICharacter ai, PlayerState player){ // bad naming convention, but this is player-ai collision
        switch (ai.getType()) {
            case WANDERING: 
                if (player.size > ai.getSize()) {
                    player.grow();
                    aICharacters.remove(ai);
                    spawnWanderingAi();
                } else{
                    //System.out.println("The player tried to eat a fish larger than himself");
                }
                break;
            case AGGRESSIVE:
            if (player.size > ai.getSize()) {
                player.grow();
                aICharacters.remove(ai);
                spawnAggressiveAi();
            } else{
               //System.out.println("player was eaten by a bigger fish");
               player.die();

            }
        
            default:
                break;
        }
    }



    private void handleAIAICollision(AICharacter ai1, AICharacter ai2) {
        if (ai1.getSize() > ai2.getSize()) {
            System.out.println(ai1.getId() + " ate " + ai2.getId());
    
            // Create a temporary PlayerState to use the grow method
            PlayerState tempState = new PlayerState(ai1.getId(), ai1.getX(), ai1.getY(), ai1.getSize(), ai1.getType());
            tempState.grow(); // Increase size
    
            // Update the size of the AI after growing
            ai1.size = tempState.size;
    
            // Remove the smaller AI and respawn it
            aICharacters.remove(ai2);
            spawnNewAI(ai2);
        } else if (ai1.getSize() < ai2.getSize()) {
            System.out.println(ai2.getId() + " ate " + ai1.getId());
    
            // Create a temporary PlayerState to use the grow method
            PlayerState tempState = new PlayerState(ai2.getId(), ai2.getX(), ai2.getY(), ai2.getSize(), ai2.getType());
            tempState.grow(); // Increase size
    
            // Update the size of the AI after growing
            ai2.size = tempState.size;
    
            // Remove the smaller AI and respawn it
            aICharacters.remove(ai1);
            spawnNewAI(ai1);
        } else {
            // If they are the same size, they bounce off each other
            System.out.println(ai1.getId() + " and " + ai2.getId() + " bounced off each other.");
            ai1.changeDirection();
            ai2.changeDirection();
        }
    }
    
    private void spawnNewAI(AICharacter ai) {
        if (ai.getType() == CharacterType.WANDERING) {
            spawnWanderingAi();
        } else if (ai.getType() == CharacterType.AGGRESSIVE) {
            spawnAggressiveAi();
        }
    }
    
    
    


     // AI CHARACTERS
    
     public abstract class AICharacter {
        protected String id;
        protected double x;
        protected double y;
        protected double size;
        protected CharacterType type;
        protected double speed;
        protected double directionX;
        protected double directionY;
        protected Random rand = new Random();
    
        public AICharacter(String id, double x, double y, double size, CharacterType type, double speed) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.size = size;
            this.type = type;
            this.speed = speed;
            changeDirection(); // Initialize direction
        }
    
        public String getId() {
            return id;
        }

        public double getX() {
            return x;
        }

        public double getY() {
            return y;
        }

        public double getSize() {
            return size;
        }

        // Generic roaming behavior
        protected void roam() {
            if (rand.nextDouble() < 0.05) {
                changeDirection(); // 5% chance to change direction
            }
            this.x += directionX * speed;
            this.y += directionY * speed;
    
            // Keep within map bounds
            if (x < 0) x = 0;
            if (x > MAP_WIDTH) x = MAP_WIDTH;
            if (y < 0) y = 0;
            if (y > MAP_HEIGHT) y = MAP_HEIGHT;
        }
    
        // Change direction randomly
        protected void changeDirection() {
            double angle = rand.nextDouble() * 2 * Math.PI;
            directionX = Math.cos(angle);
            directionY = Math.sin(angle);
        }
    
        public abstract void move();
    
        public CharacterType getType() {
            return this.type;
        }
    }
    public class WanderingAi extends AICharacter{ // just wanders around (chill like that)
        /*
         * These could seek out players when nearby but that sounds like a pain in the ass to implement
         * maybe they wont be aggressive and just serve as a better alternative to food provided 
         * player has adequate size
         * 
         * this change will require modification to how the ID system works (not very difficult just requires a different function to spawn each AI)
         * 
         *  potentially make them run away if the player is nearby (will do if extra time as the maths sounds like a pain)
         */
        private double speed;
        private double directionX;
        private double directionY;
        private Random rand = new Random();
        private final CharacterType type = CharacterType.WANDERING;


        public WanderingAi(String id, double x, double y, double size) {
            super(id, x, y, size, CharacterType.WANDERING, 5);
        }
        
        @Override
        public void move() {
          roam();
        }

    

        public CharacterType getType(){
            return this.type;
        }
        
    }
    public class AggressiveAi extends AICharacter {
        private static final double CHASE_RADIUS = 300;
        private double chaseSpeed;
    
        public AggressiveAi(String id, double x, double y, double size) {
            super(id, x, y, size, CharacterType.AGGRESSIVE, 5);
            this.chaseSpeed = 3;
            this.type = CharacterType.AGGRESSIVE;
        }
    
        @Override
        public void move() {
            PlayerState closestEntity = findClosestEntity();
        
            if (closestEntity != null && isWithinChaseRadius(closestEntity)) {
                chaseEntity(closestEntity);
            } else {
                roam();
            }
        }
        
        private void chaseEntity(PlayerState entity) {
            double dx = entity.x - this.x;
            double dy = entity.y - this.y;
            double distance = Math.hypot(dx, dy);
        
            // Normalize direction
            double directionX = dx / distance;
            double directionY = dy / distance;
        
            // Move towards the target
            this.x += directionX * chaseSpeed;
            this.y += directionY * chaseSpeed;
        
            // Keep within map bounds
            if (x < 0) x = 0;
            if (x > MAP_WIDTH) x = MAP_WIDTH;
            if (y < 0) y = 0;
            if (y > MAP_HEIGHT) y = MAP_HEIGHT;
        }
    
        private boolean isWithinChaseRadius(PlayerState player) {
            double dx = player.x - this.x;
            double dy = player.y - this.y;
            double distance = Math.hypot(dx, dy);
            return distance < CHASE_RADIUS;
        }
    
        // chase player is kinda void now as ai chase wanderers also
        // private void chasePlayer(PlayerState player) {
        //     double dx = player.x - this.x;
        //     double dy = player.y - this.y;
        //     double distance = Math.hypot(dx, dy);
    
        //     // Normalize direction
        //     double directionX = dx / distance;
        //     double directionY = dy / distance;
    
        //     // Move towards the player at a slower speed
        //     this.x += directionX * chaseSpeed;
        //     this.y += directionY * chaseSpeed;
    
        //     // Keep within map bounds
        //     if (x < 0) x = 0;
        //     if (x > MAP_WIDTH) x = MAP_WIDTH;
        //     if (y < 0) y = 0;
        //     if (y > MAP_HEIGHT) y = MAP_HEIGHT;
        // }
    
        private PlayerState findClosestEntity() {
            PlayerState closest = null;
            double minDistance = Double.MAX_VALUE;
        
            // Check both players and AI characters
            for (PlayerState player : players.values()) {
                double distance = Math.hypot(player.x - this.x, player.y - this.y);
                if (distance < minDistance) {
                    minDistance = distance;
                    closest = player;
                }
            }
        
            // Check AI characters as well
            for (AICharacter ai : aICharacters) {
                // Skip self-check
                if (ai == this) continue;
                
                double distance = Math.hypot(ai.getX() - this.x, ai.getY() - this.y);
                if (distance < minDistance) {
                    minDistance = distance;
                    closest = new PlayerState(ai.getId(), ai.getX(), ai.getY(), ai.getSize(), ai.getType());
                }
            }
        
            return closest;
        }
    }
    
     
}
