package traffic;

/** One vehicle on a road. pos = distance of its front bumper from the start of the road (metres). */
public class Vehicle {
    public final int id;
    public final int road;          // 0=N 1=E 2=S 3=W
    public final String type;       // car, bike, bus, truck
    public final double len, maxSpeed;
    public double pos = 0, speed = 0, wait = 0;
    public boolean crossed = false; // has it passed the stop line?

    public Vehicle(int id, int road, String type, double wait) {
        this.id = id; this.road = road; this.type = type; this.wait = wait;
        switch (type) {
            case "bike":  len = 2.0;  maxSpeed = 13;  break;
            case "bus":   len = 11.0; maxSpeed = 9.5; break;
            case "truck": len = 7.5;  maxSpeed = 9.5; break;
            default:      len = 4.2;  maxSpeed = 12;
        }
    }
}
