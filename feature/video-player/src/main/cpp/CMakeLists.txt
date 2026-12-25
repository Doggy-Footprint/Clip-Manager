cmake_minimum_required(VERSION 3.22.1)
project(clipplayer CXX)
set(CMAKE_CXX_STANDARD 17)

set(FFMPEG_INCLUDE ${CMAKE_SOURCE_DIR}/include)
set(FFMPEG_LIB_DIR ${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI})

foreach(FF_LIB avformat avcodec avutil swresample swscale)
    add_library(${FF_LIB} SHARED IMPORTED)
    set_target_properties(${FF_LIB} PROPERTIES IMPORTED_LOCATION ${FFMPEG_LIB_DIR}/lib${FF_LIB}.so)
endforeach()

add_library(clipplayer SHARED
    export_jni.cpp
    jni_bridge.cpp
    export/FrameExport.cpp
    export/GifExport.cpp
    export/GifPalette.cpp
    export/MediaOutput.cpp
    export/Mp3Export.cpp
    export/UprightScaler.cpp
    export/VideoFrames.cpp
    player/Player.cpp
    player/AudioDecoder.cpp
    player/AudioOutput.cpp
    player/AudioRenderer.cpp
    player/Demuxer.cpp
    player/FramePresenter.cpp
    player/HwVideoDecoder.cpp
    player/KeyframeIndex.cpp
    player/MediaStreams.cpp
    player/SubtitleCues.cpp
    player/SwVideoDecoder.cpp
    player/TimeStretch.cpp
    player/VideoRenderer.cpp
    player/VideoWindow.cpp
)

target_include_directories(clipplayer PRIVATE ${FFMPEG_INCLUDE})

target_link_libraries(clipplayer
    log
    android
    mediandk
    avformat
    avcodec
    avutil
    swresample
    swscale
)
