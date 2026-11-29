package org.paternostro.elkromm.serializer;

import org.junit.Test;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.ElkrommTestUtils;
import org.paternostro.elkromm.dto.Input;
import org.paternostro.elkromm.dto.Keypad;
import org.paternostro.elkromm.dto.SingleKeypad;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class SingleKeypadTest {
    @Test
    public void test()
    {
        boolean[]       associatedPartitions = { false, false, false, false, false, true, false, false };
        SingleKeypad    singleKeypad = new SingleKeypad((byte)1, new Keypad(1, "2.71", 
                                        new Input(1, Input.Configuration.IC_NORMALLY_CLOSED_DOUBLE_BALANCED, Input.Specialization.IS_WAY, Input.Sensitivity.IS_HIGH, Input.Flags.IF_EXCLUSION_ENABLED.getValue(), Input.Video.IV_CAMERA_3, associatedPartitions, "input 1", Input.Delay.ID_30_SECS),
                                        new Input(2, Input.Configuration.IC_NORMALLY_CLOSED_BALANCED, Input.Specialization.IS_DELAYED, Input.Sensitivity.IS_HIGH, Input.Flags.IF_OR_PARTITIONS.getValue(), Input.Video.IV_CAMERA_2, associatedPartitions, "input 2", Input.Delay.ID_20_SECS),
                                    Keypad.Enablings.KE_ENTRY.getValue(), associatedPartitions, Keypad.AudioFeatures.KA_NONE.getValue(), "Keypad 1" ));

        byte[]  data = ElkrommFactory.getFactory().getSingleKeypadSerializer().serialize(singleKeypad);

        assert data.length == 112 : "Wrong length";

        SingleKeypad    singleKeypad2 = ElkrommFactory.getFactory().getSingleKeypadSerializer().deserialize(data);

        assert singleKeypad.getIndex() == singleKeypad2.getIndex() : "Expected " + singleKeypad.getIndex() + " got " + singleKeypad2.getIndex();
        assert singleKeypad.getKeypad().getAddress() == singleKeypad2.getKeypad().getAddress() : "Expected address " + singleKeypad.getKeypad().getAddress() + " got " + singleKeypad2.getKeypad().getAddress();
        assert singleKeypad.getKeypad().getVersion().equals(singleKeypad2.getKeypad().getVersion()) : "Expected version " + singleKeypad.getKeypad().getVersion() + " got " + singleKeypad2.getKeypad().getVersion();

        ElkrommTestUtils.assertEquals(singleKeypad.getKeypad().getFirstInput(), singleKeypad2.getKeypad().getFirstInput());
        ElkrommTestUtils.assertEquals(singleKeypad.getKeypad().getSecondInput(), singleKeypad2.getKeypad().getSecondInput());
        
        assert singleKeypad.getKeypad().getEnablings() == singleKeypad2.getKeypad().getEnablings();

        for (int k = 0; k < ElkrommFacade.MAX_PARTITIONS; k++) {
            assert singleKeypad.getKeypad().getAssociatedPartitions()[k] == singleKeypad2.getKeypad().getAssociatedPartitions()[k];
        }

        assert singleKeypad.getKeypad().getAudioFeatures() == singleKeypad2.getKeypad().getAudioFeatures();
        assert singleKeypad.getKeypad().getName().equals(singleKeypad2.getKeypad().getName()) : "Expected name " + singleKeypad.getKeypad().getName() + " got " + singleKeypad2.getKeypad().getName();
    }
}
