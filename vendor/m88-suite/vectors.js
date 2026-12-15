// https://github.com/mur1ll0/m88-suite/blob/main/protocol/vectors.json · MIT · response samples only
const samples = [
 {name:'status_rsp',type:1,seq:1,cmd:2,tlv:[{tag:1,value:'48'},{tag:2,value:'00'},{tag:5,value:'01'},{tag:7,value:'01'}],hex:'4d380101010002000c000101480201000501010701015384'},
 {name:'info_rsp',type:1,seq:65535,cmd:1,tlv:[{tag:33,value:'6d383873756974652d302e312e30'}],hex:'4d380101ffff01001000210e6d383873756974652d302e312e306ebc'}
];