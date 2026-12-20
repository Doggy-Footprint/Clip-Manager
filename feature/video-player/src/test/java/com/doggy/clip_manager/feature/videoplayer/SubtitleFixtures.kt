package com.doggy.clip_manager.feature.videoplayer

import java.nio.charset.Charset

internal val koreanAndEnglishSami = """
    <SAMI><HEAD><STYLE TYPE="text/css"><!--
    .KRCC { Name: Korean; lang: ko-KR; SAMIType: CC; }
    .ENCC { Name: English; lang: en-US; SAMIType: CC; }
    --></STYLE></HEAD><BODY>
    <SYNC Start=1000><P Class=KRCC>안녕하세요
    <SYNC Start=1000><P Class=ENCC>Hello there
    <SYNC Start=4000><P Class=KRCC>&nbsp;
    <SYNC Start=4000><P Class=ENCC>&nbsp;
    </BODY></SAMI>
""".trimIndent().toByteArray(Charset.forName("x-windows-949"))
