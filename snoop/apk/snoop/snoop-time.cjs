// btsnoop 타임스탬프의 하위 32비트 순환과 관계없이 간격을 유지한다.
module.exports = (buf,offset) => Number(buf.readBigUInt64BE(offset) - 0x00dcddb30f2f8000n) / 1e6;
