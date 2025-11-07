package tigerwars_milestone3.net;

import java.io.Serializable;


public class PlayerState implements Serializable{
    /* 
     * This class stores the player ID, position and size
     * for ease of use, AI's are considered characters.
     * 
     */
    public String playerId;
    public double x, y;
    public double size;
    public int score;
    public CharacterType type; 


    public PlayerState(String playerId, double x, double y, double size, CharacterType type) {
        this.playerId = playerId;
        this.x = x;
        this.y = y;
        this.size = size;
        this.score = 0;
        this.type = type;
    }
    
    
    public void grow(){
        size *= 1.1;
    }

    public void die(){ // should only be called if player dies
        this.size = 20;
        this.x = Math.random() * 2000;
        this.y= Math.random() * 2000;
    }



}
