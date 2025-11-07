package tigerwars_milestone3.net;

import java.io.Serializable;
/*
 * This is what the players will send to the server to tell what direction they're going
 * 
 * 
 * 
 */
public class InputMessage implements Serializable {
    public String playerId;
    public int velocityX, velocityY;

    public InputMessage(String playerId, int vx, int vy) {
        this.playerId = playerId;
        this.velocityX = vx;
        this.velocityY = vy;
    }
}
