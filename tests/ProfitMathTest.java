import com.profitlens.app.ProfitMath;

public class ProfitMathTest {
    static void close(double actual,double expected) {
        if(Math.abs(actual-expected)>0.000001 || !Double.isFinite(actual))
            throw new AssertionError("Expected "+expected+", got "+actual);
    }
    public static void main(String[] args) {
        close(ProfitMath.contribution(1000,450,15,75,50,0),275);
        close(ProfitMath.contribution(100,120,10,5,0,0),-35);
        close(ProfitMath.targetPrice(450,15,75,50,0,25),575.0/0.60);
        close(ProfitMath.contribution(ProfitMath.targetPrice(450,15,75,50,0,25),450,15,75,50,0)
            / ProfitMath.targetPrice(450,15,75,50,0,25),0.25);
        if(!Double.isNaN(ProfitMath.targetPrice(100,60,0,0,0,40))) throw new AssertionError("Impossible target");
        System.out.println("ProfitMath tests passed");
    }
}
