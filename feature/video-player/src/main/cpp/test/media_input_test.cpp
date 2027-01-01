#include "../export/FfmpegPtr.h"

#include <arpa/inet.h>
#include <netinet/in.h>
#include <poll.h>
#include <sys/socket.h>
#include <unistd.h>

#include <atomic>
#include <cassert>
#include <csignal>
#include <cstdio>
#include <filesystem>
#include <fstream>
#include <set>
#include <sstream>
#include <string>
#include <thread>
#include <vector>

#include "PlayableFormats.h"

namespace fs = std::filesystem;

namespace {

const std::set<std::string> kNoFfmpegWriter{"live_flv", "dhav"};

std::set<std::string> namesIn(const std::string &list) {
    std::set<std::string> names;
    std::stringstream rest(list);
    for (std::string name; std::getline(rest, name, ',');) names.insert(name);
    return names;
}

class LocalServer {
public:
    LocalServer() : socket_(socket(AF_INET, SOCK_STREAM, 0)) {
        sockaddr_in address{};
        address.sin_family = AF_INET;
        address.sin_addr.s_addr = htonl(INADDR_LOOPBACK);
        socklen_t size = sizeof(address);
        assert(bind(socket_, reinterpret_cast<sockaddr *>(&address), size) == 0);
        assert(listen(socket_, 16) == 0);
        assert(getsockname(socket_, reinterpret_cast<sockaddr *>(&address), &size) == 0);
        port_ = ntohs(address.sin_port);
        thread_ = std::thread([this] {
            while (!stopping_) answer(20);
        });
    }

    std::string url(const std::string &file) const { return "http://127.0.0.1:" + std::to_string(port_) + "/" + file; }

    int requests() {
        stopping_ = true;
        thread_.join();
        while (answer(0)) {
        }
        close(socket_);
        return requests_;
    }

private:
    bool answer(int waitMs) {
        pollfd waiting{socket_, POLLIN, 0};
        if (poll(&waiting, 1, waitMs) != 1) return false;
        int client = accept(socket_, nullptr, nullptr);
        ++requests_;
        char request[2048];
        recv(client, request, sizeof(request), 0);
        const char reply[] = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n";
        send(client, reply, sizeof(reply) - 1, 0);
        close(client);
        return true;
    }

    int socket_;
    int port_ = 0;
    std::atomic<bool> stopping_{false};
    int requests_ = 0;
    std::thread thread_;
};

std::string dash(const std::string &url) {
    return R"(<?xml version="1.0"?><MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" mediaPresentationDuration="PT10S" )"
           R"(profiles="urn:mpeg:dash:profile:isoff-on-demand:2011">)"
           R"(<Period><AdaptationSet mimeType="video/mp4" contentType="video"><Representation id="1" bandwidth="1000">)"
           "<BaseURL>" + url + "</BaseURL></Representation></AdaptationSet></Period></MPD>";
}

std::string hls(const std::string &url) {
    return "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:10\n#EXTINF:10,\n" + url + "\n#EXT-X-ENDLIST\n";
}

std::string concat(const std::string &url) { return "ffconcat version 1.0\nfile " + url + "\n"; }

struct Playlist {
    const char *format;
    std::string (*text)(const std::string &url);
    const char *neighbour;
};

const Playlist kPlaylists[] = {{"dash", dash, "part.mp4"}, {"hls", hls, "part.ts"}, {"concat", concat, "part.mp4"}};

bool isRecognized(std::string text, const AVInputFormat *format) {
    int size = static_cast<int>(text.size());
    text.append(AVPROBE_PADDING_SIZE, '\0');
    AVProbeData probe{"list.m3u8", reinterpret_cast<unsigned char *>(text.data()), size, nullptr};
    return av_probe_input_format(&probe, 1) == format;
}

std::string savedAsVideo(const fs::path &folder, const Playlist &playlist, const LocalServer &server) {
    std::string path = folder / (std::string(playlist.format) + ".mp4");
    std::ofstream(path) << playlist.text(server.url("part.mp4"));
    return path;
}

void openWithEveryProtocol(const std::string &path, const AVInputFormat *format) {
    AVDictionary *options = nullptr;
    av_dict_set(&options, "protocol_whitelist", "file,http,tcp", 0);
    av_dict_set(&options, "allowed_extensions", "ALL", 0);
    av_dict_set(&options, "extension_picky", "0", 0);
    av_dict_set(&options, "safe", "0", 0);
    AVFormatContext *opened = nullptr;
    if (avformat_open_input(&opened, path.c_str(), format, &options) == 0) {
        avformat_find_stream_info(opened, nullptr);
        avformat_close_input(&opened);
    }
    av_dict_free(&options);
}

void aPlaylistNamedLikeAVideoIsRefusedWithoutAskingItsAddress(const fs::path &folder) {
    for (const Playlist &playlist : kPlaylists) {
        LocalServer server;
        bool opened = clip::openInput(savedAsVideo(folder, playlist, server)) != nullptr;
        int requests = server.requests();
        std::printf("  %s named .mp4: %d requests, %s\n", playlist.format, requests, opened ? "opened" : "refused");
        assert(requests == 0 && !opened);
    }
}

void thosePlaylistsDoAskTheirAddressWhenTheFormatIsAllowed(const fs::path &folder) {
    for (const Playlist &playlist : kPlaylists) {
        const AVInputFormat *format = av_find_input_format(playlist.format);
        if (format == nullptr) {
            std::printf("  %s: this FFmpeg cannot read it\n", playlist.format);
            continue;
        }
        LocalServer server;
        assert(isRecognized(playlist.text(server.url("part.mp4")), format));
        openWithEveryProtocol(savedAsVideo(folder, playlist, server), format);
        assert(server.requests() > 0);
    }
}

void aPlaylistOfAVideoInTheSameFolderIsRefusedToo(const fs::path &folder, const fs::path &samples) {
    fs::copy_file(samples / "mov" / "clip.mp4", folder / "part.mp4", fs::copy_options::overwrite_existing);
    fs::copy_file(samples / "mpegts" / "clip.ts", folder / "part.ts", fs::copy_options::overwrite_existing);
    int opened = 0;
    for (const Playlist &playlist : kPlaylists) {
        assert(clip::openInput(folder / playlist.neighbour));
        fs::path path = folder / (std::string(playlist.format) + ".mp4");
        std::ofstream(path) << playlist.text(playlist.neighbour);
        bool opens = clip::openInput(path) != nullptr;
        std::printf("  %s of %s in the same folder: %s\n", playlist.format, playlist.neighbour, opens ? "opened" : "refused");
        opened += opens;
    }
    assert(opened == 0);
}

void everyFormatOfTheAppOpens(const fs::path &samples) {
    for (const std::string &format : namesIn(clip::kPlayableFormats)) {
        if (kNoFfmpegWriter.count(format) != 0) {
            assert(!fs::exists(samples / format));
            continue;
        }
        int opened = 0;
        for (const fs::directory_entry &sample : fs::directory_iterator(samples / format)) {
            clip::InputPtr input = clip::openInput(sample.path());
            std::printf("  %s: %s\n", sample.path().filename().c_str(), input ? input->iformat->name : "refused");
            assert(input && namesIn(input->iformat->name).count(format) != 0);
            assert(input->nb_streams > 0 && avcodec_find_decoder(input->streams[0]->codecpar->codec_id) != nullptr);
            ++opened;
        }
        assert(opened > 0);
    }
}

void subtitlesInsideAnAviAreRead(const fs::path &avi) {
    clip::InputPtr input = clip::openInput(avi);
    assert(input && input->nb_streams == 2);
    clip::PacketPtr packet(av_packet_alloc());
    std::string words;
    while (av_read_frame(input.get(), packet.get()) >= 0) {
        if (packet->stream_index == 1) words.append(reinterpret_cast<char *>(packet->data), packet->size);
        av_packet_unref(packet.get());
    }
    assert(words == "HELLO");
}

}

int main(int argc, char **argv) {
    assert(argc == 2);
    std::signal(SIGPIPE, SIG_IGN);
    av_log_set_level(AV_LOG_QUIET);
    fs::path samples = argv[1];
    fs::path playlists = samples / "playlists";
    fs::create_directories(playlists);
    thosePlaylistsDoAskTheirAddressWhenTheFormatIsAllowed(playlists);
    aPlaylistNamedLikeAVideoIsRefusedWithoutAskingItsAddress(playlists);
    aPlaylistOfAVideoInTheSameFolderIsRefusedToo(playlists, samples);
    everyFormatOfTheAppOpens(samples);
    subtitlesInsideAnAviAreRead(samples / "withSubtitles" / "clip.avi");
    std::puts("MediaInput tests: all passed");
    return 0;
}
