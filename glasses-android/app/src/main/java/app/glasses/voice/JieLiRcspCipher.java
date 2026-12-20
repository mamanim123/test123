package app.glasses.voice;

/**
 * JieLi RCSP 대칭 블록 암호 (HeyCyan A02S 계열 연결 인증 핸드셰이크).
 * 16바이트 블록 · 16바이트 키 · 8라운드 SPN, S-box 2개와 상수표 기반 키 스케줄.
 * AES 도 TEA 도 아니다. reference(JieLiRcspCipher.kt)를 그대로 옮긴 것이다.
 */
final class JieLiRcspCipher {
    private JieLiRcspCipher() {}

    /** 안경 RCSP 검증이 쓰는 방향 값. */
    static final int RCSP_DIR = 1;

    private static final int MASK = 0x9999;

    private static final int[] PERM = {8, 11, 12, 15, 2, 1, 6, 5, 10, 9, 14, 13, 0, 7, 4, 3};

    private static final byte[] SBOX1 = hex(
        "012de293be4515ae780387a4b838cf3f08670994eb26a86bbd18341bbbbf72f74035489c512f3b55e3c09fd8d3f38db1" +
        "ffa73edc8677d7a611fbf4ba92916483f133efda2cb5b22b88d199cb8c841d14819771ca5fa38b573c82c4525c1ce8a0" +
        "04b4854af61354b6df0c1a8edee039fc209b244ea9989eabf260d06ceafac7d900d41f6e43bcec5389fe7a5d49c932c2" +
        "f99af86d16db599644e9cde646428f0ac1ccb965b0d2c6ac1e4162292e0e7450025ac3257b8a2a5bf0060d476f709d7e" +
        "10ce1227d54c4fd679306836757de4ed806a9037a25e76aac57f3dafa5e51961fd4d7cb70beead4b22f5e7732321c805" +
        "e166ddb3586963560fa1319517073a28");

    private static final byte[] SBOX2 = hex(
        "8000b00960efb9fd10129fe469baadf8c038c2654f0694fc19de6a1b5d4ea88270ede8ec72b315c3ffabb6474401ac25" +
        "c9fa8e411a21cbd30d6efe2658da320f20a99d8498059cbb228c63e7c5e173c6af245b876627f757f496b1b75c8bd554" +
        "79dfaaf63ea3f111caf5d1177b9383bcbd521eebaeccd63508c88ab4e2cdbfd9d050593f4d62340a4888b5564c2e6b9e" +
        "d23d3c0313fb9751754a917123be762a5ff9d4550bdc37311674d777a7e607dba42f46f3614567e30ca23b1c8518041d" +
        "29a08fb25ad8a67eee8d534ba19ac10e7a49a52c81c4c7362b7f439533f26c686df00228cedd9bea5e997c1486cfe542" +
        "b840782d3ae9641f92907d396fe08930");

    private static final byte[] KCONST_WIDE = hex(
        "fe7204061e740406427404068474040677f156247e471b86bd708e1e3b73160364ac285ac9b337c50a10b7a3bab19746" +
        "3d05dc666ef69af80d589567c6aaabeca0689b96d4ebbf434936e96a89d8c38a946399bc7bbec122bb5c71d51f92575d" +
        "8f44411d51e64017fbfd193234b8612aca236fda39f7a2017fd631e7de8004dd2c5982afa8e00fcda1123e30d11cd03a" +
        "33722e4f9002130675ce87c2efb2ad7d3815e1529f7a6c2f27c4e281a9cf8dc0d7dfff6076148c5e5509e408c74220fc" +
        "d25091d94c629ee8b9a6f91a00210bfa359c4e4b6948cb0ec8a45bea8407b418f4ae6bdba7cc3f8b4a0c3c25e5544d45" +
        "83ed11f0b05393f27426b59d6d7cf32df156247e471b86bd708e1e3b731603b6ac285ac9b337c50a10b7a3bab1974688" +
        "0000ff5500000000000f0000607d0406fa7b0406567e0406ccffffffdcffffff56feffffd85f0c06000000002e830406" +
        "000000009c830406d4830406df5f0c06");

    private static final int KCONST_225F_OFF = 0x2f;

    private static int bit(int i) { return (MASK >>> i) & 1; }

    /** 16바이트 키를 272바이트 라운드 키 스케줄로 확장한다. */
    static byte[] keySchedule(byte[] key) {
        if (key.length != 16) throw new IllegalArgumentException("link key must be 16 bytes");
        byte[] out = new byte[0x110];
        System.arraycopy(key, 0, out, 0, 16);
        int chk = 0;
        for (byte b : key) chk ^= (b & 0xFF);
        int[] w = new int[17];
        for (int i = 0; i < 16; i++) w[i] = key[i] & 0xFF;
        w[16] = chk;
        for (int r = 0; r < 16; r++) {
            for (int j = 0; j < 17; j++) {
                int v = w[j];
                w[j] = ((v << 3) | (v >>> 5)) & 0xFF; // ROL-3, 라운드마다 누적
            }
            for (int k = 0; k < 16; k++) {
                int word = w[(r + 1 + k) % 17];
                int kc = KCONST_WIDE[KCONST_225F_OFF + r * 0x10 - k] & 0xFF; // 내림차순으로 읽는다
                out[0x10 + r * 0x10 + k] = (byte) ((word + kc) & 0xFF);
            }
        }
        return out;
    }

    /** 8라운드 SPN 본체. direction 은 모드 값이며, 쓰이는 S-box 와 순열은 항상 순방향이다. */
    static byte[] core(byte[] block, byte[] sched, int direction) {
        if (block.length != 16) throw new IllegalArgumentException("block must be 16 bytes");
        int[] state = new int[16];
        for (int i = 0; i < 16; i++) state[i] = block[i] & 0xFF;
        int[] l = state.clone(); // 원본 블록 사본. 2라운드 premix 에 쓴다
        for (int rnd = 0; rnd < 8; rnd++) {
            int base = rnd * 0x20;
            if (direction != 0 && rnd == 2) premix(state, l);
            keyAdd(state, sched, base, true);      // STEP2
            for (int i = 0; i < 16; i++) state[i] = (bit(i) == 1 ? SBOX1 : SBOX2)[state[i]] & 0xFF;
            keyAdd(state, sched, base + 0x10, false); // STEP4 (반대 극성)
            l2(state); perm(state); l2(state); perm(state); l2(state); perm(state); l2(state); // 확산
        }
        keyAdd(state, sched, 0x100, true); // 마지막 휘트닝
        byte[] out = new byte[16];
        for (int i = 0; i < 16; i++) out[i] = (byte) state[i];
        return out;
    }

    /** 안경이 기대하는 16바이트 응답 = 암호(챌린지) 를 링크키로 변환한 값. */
    static byte[] transform(byte[] key, byte[] block) {
        return core(block, keySchedule(key), RCSP_DIR);
    }

    private static void keyAdd(int[] state, byte[] key, int off, boolean xorWhenBit) {
        for (int i = 0; i < 16; i++) {
            boolean set = bit(i) == 1;
            boolean doXor = xorWhenBit == set;
            int k = key[off + i] & 0xFF;
            state[i] = doXor ? (state[i] ^ k) : ((state[i] + k) & 0xFF);
        }
    }

    private static void l2(int[] s) { // 쌍 (a,b) -> (2a+b, a+b)
        for (int j = 0; j < 16; j += 2) {
            int a = s[j], b = s[j + 1];
            s[j] = (2 * a + b) & 0xFF;
            s[j + 1] = (a + b) & 0xFF;
        }
    }

    private static void perm(int[] s) {
        int[] src = s.clone();
        for (int i = 0; i < 16; i++) s[i] = src[PERM[i]];
    }

    private static void premix(int[] state, int[] l) { // 2라운드 premix
        for (int i = 0; i < 16; i++)
            state[i] = bit(i) == 1 ? (state[i] ^ l[i]) : ((state[i] + l[i]) & 0xFF);
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++)
            out[i] = (byte) ((Character.digit(s.charAt(i * 2), 16) << 4) | Character.digit(s.charAt(i * 2 + 1), 16));
        return out;
    }
}
