package com.june.im;

import com.june.im.common.util.TimeUtil;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class JuneImApplicationTests {

    @Test
    void time(){
        String currentDateStamp = TimeUtil.getCurrentDateStamp();

        System.out.println(currentDateStamp);
    }

}
