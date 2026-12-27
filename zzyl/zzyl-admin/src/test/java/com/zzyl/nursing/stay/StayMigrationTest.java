package com.zzyl.nursing.stay;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StayMigrationTest extends StayFixture
{
    @Test
    void replayDoesNotReplaceOldStayOrHistory() throws Exception
    {
        historySchema();
        db.update("insert into stay_change(check_in_id,revision,action_type,operator_name,old_bed_number,old_bed_fee)"
            + " values(100,1,'MOVE','合成员工','A',100)");
        historySchema();
        assertEquals(1, db.queryForObject("select count(*) from stay_change where check_in_id=100", Integer.class));
        assertEquals(1, db.queryForObject("select count(*) from contract where check_in_id=100", Integer.class));
    }
}
