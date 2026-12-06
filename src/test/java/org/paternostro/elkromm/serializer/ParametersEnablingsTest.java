package org.paternostro.elkromm.serializer;

import org.junit.Test;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.ElkrommTestUtils;
import org.paternostro.elkromm.dto.ParametersEnablings;
import org.paternostro.elkromm.dto.ParametersEnablings.AlarmCount;
import org.paternostro.elkromm.dto.ParametersEnablings.DST;
import org.paternostro.elkromm.dto.ParametersEnablings.Enabling;
import org.paternostro.elkromm.dto.ParametersEnablings.Help;
import org.paternostro.elkromm.dto.ParametersEnablings.HelpKeypad;
import org.paternostro.elkromm.dto.ParametersEnablings.Month;
import org.paternostro.elkromm.dto.ParametersEnablings.Notice;
import org.paternostro.elkromm.dto.ParametersEnablings.Play;
import org.paternostro.elkromm.dto.ParametersEnablings.PowerLack;
import org.paternostro.elkromm.dto.ParametersEnablings.Time;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class ParametersEnablingsTest {
    @Test
    public void test()
    {
        ParametersEnablings pe = new ParametersEnablings(Time.PET_30_SECS, Time.PET_60_SECS, Time.PET_90_SECS, AlarmCount.PEAC_FOUR, PowerLack.PEPL_4_HOUR, Play.PEP_SECTS.getValue(), Help.PEH_ENABLE, HelpKeypad.PEHK_KEYPAD_5, Enabling.PEE_ENABLE, Enabling.PEE_DISABLE, Notice.PEN_15_MINS, DST.PED_ENABLE.getValue(), Month.PEM_OCTOBER, Month.PEM_MARCH);
        byte[]              data = ElkrommFactory.getFactory().getParametersEnablingsSerializer().serialize(pe);

        assert data.length == 30 : "Wrong length";

        ParametersEnablings pe2 = ElkrommFactory.getFactory().getParametersEnablingsSerializer().deserialize(data);

        ElkrommTestUtils.assertEquals(pe, pe2);
    }
}
