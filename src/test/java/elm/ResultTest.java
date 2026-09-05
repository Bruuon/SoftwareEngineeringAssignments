package elm;

import elm.common.Result;
import org.junit.jupiter.api.Test;         
import static org.junit.jupiter.api.Assertions.*; 

public class ResultTest 
{

    @Test
    public void testSuccessWithData() 
    {
        String dataText = "测试内容";
        Result<String> result = Result.success(dataText);

        assertEquals(Integer.valueOf(1), result.getCode());
        assertEquals(dataText, result.getData());
    }

    @Test
    public void testError() 
    {
        String message = "操作出错";
        Result<?> result = Result.error(message);

        assertEquals(Integer.valueOf(0), result.getCode());
        assertEquals(message, result.getMsg());
    }

    @Test
    public void testAddMethod() 
    {
        Result<Integer> result = Result.success(200);
        result.add("token", "abc123");

        assertEquals("abc123", result.getMap().get("token"));
    }
}