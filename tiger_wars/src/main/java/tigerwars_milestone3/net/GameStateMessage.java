package tigerwars_milestone3.net;


import java.io.Serializable;
import java.util.List;
/*
 * This class will be used to track all player states
 * 
 * 
 * 
 */
public class GameStateMessage implements Serializable {
    public List<PlayerState> players;
    public List<FoodState> foodItems;

    public GameStateMessage(List<PlayerState> players, List<FoodState> foodItems) {
        this.players = players;
        this.foodItems = foodItems;
    }
}
