import com.smartclinic.redial.RetryPolicy;
import static com.smartclinic.redial.RetryPolicy.Result.*;
public class RetryPolicyTest {
    private static int checks;
    private static void expect(boolean expected, boolean actual) {
        if (expected != actual) throw new AssertionError("expected " + expected + ", got " + actual);
        checks++;
    }
    public static void main(String[] args) {
        expect(true, RetryPolicy.canRetry(BUSY,true,true,1,100,0,0));
        expect(true, RetryPolicy.canRetry(BUSY,true,true,99,100,0,0));
        expect(false, RetryPolicy.canRetry(BUSY,true,true,100,100,0,0));
        expect(false, RetryPolicy.canRetry(BUSY,true,true,1,101,0,0));
        expect(false, RetryPolicy.canRetry(CONNECTED,true,true,1,100,0,0));
        expect(false, RetryPolicy.canRetry(OTHER,true,true,1,100,0,0));
        expect(false, RetryPolicy.canRetry(BUSY,false,true,1,100,0,0));
        expect(false, RetryPolicy.canRetry(BUSY,true,false,1,100,0,0));
        expect(false, RetryPolicy.canRetry(BUSY,true,true,1,100,1200000,0));
        expect(true, RetryPolicy.canRetry(BUSY,true,true,1,100,1199999,0));
        expect(false, RetryPolicy.canRetry(BUSY,true,true,1,100,1190000,10000));
        expect(false, RetryPolicy.canRetry(BUSY,true,true,1,100,0,-1));
        expect(false, RetryPolicy.canRetry(BUSY,true,true,1,100,0,120001));
        expect(true, RetryPolicy.canRetry(BUSY,true,true,1,100,0,120000));
        expect(true, RetryPolicy.validConfig(1,0));
        expect(true, RetryPolicy.validConfig(100,0));
        expect(true, RetryPolicy.validConfig(100,120));
        expect(false, RetryPolicy.validConfig(101,0));
        expect(false, RetryPolicy.validConfig(0,0));
        expect(false, RetryPolicy.validConfig(1,-1));
        expect(false, RetryPolicy.validConfig(1,121));
        System.out.println(checks + " retry-policy checks passed.");
    }
}
