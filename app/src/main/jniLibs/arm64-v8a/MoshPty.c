/* JNI PTY bridge for the mosh client. Allocates a pty, forks+execs the
 * bundled mosh-client in it, and exposes read/write/resize/close over the
 * master fd. Pure C (bionic libc only), no C++ runtime. */
#include <jni.h>
#include <stdlib.h>
#include <unistd.h>
#include <fcntl.h>
#include <string.h>
#include <errno.h>
#include <sys/ioctl.h>
#include <sys/wait.h>

static int g_master = -1;
static pid_t g_pid = -1;

static int set_nonblock(int fd) {
    int flags = fcntl(fd, F_GETFL, 0);
    if (flags < 0) return -1;
    return fcntl(fd, F_SETFL, flags | O_NONBLOCK);
}

/* returns (pid<<32)|master, or -1 on failure */
JNIEXPORT jlong JNICALL
Java_com_sshterm_mosh_MoshPty_nativeSpawn(JNIEnv *env, jclass clazz,
        jstring binary, jobjectArray argv, jstring terminfo, jstring moshKey) {
    const char *bin = (*env)->GetStringUTFChars(env, binary, 0);
    jsize n = (*env)->GetArrayLength(env, argv);
    char **args = calloc(n + 1, sizeof(char*));
    for (jsize i = 0; i < n; i++) {
        jstring s = (jstring)(*env)->GetObjectArrayElement(env, argv, i);
        args[i] = strdup((*env)->GetStringUTFChars(env, s, 0));
    }
    args[n] = NULL;
    const char *ti = (*env)->GetStringUTFChars(env, terminfo, 0);
    const char *key = (*env)->GetStringUTFChars(env, moshKey, 0);

    int master = posix_openpt(O_RDWR | O_NOCTTY);
    if (master < 0) return -1;
    if (grantpt(master) || unlockpt(master)) { close(master); return -1; }
    char *slave = ptsname(master);
    if (!slave) { close(master); return -1; }
    int sfd = open(slave, O_RDWR);
    if (sfd < 0) { close(master); return -1; }

    pid_t pid = fork();
    if (pid < 0) { close(sfd); close(master); return -1; }
    if (pid == 0) {
        /* child: become session leader on the pty */
        setsid();
        ioctl(sfd, TIOCSCTTY, 0);
        dup2(sfd, 0); dup2(sfd, 1); dup2(sfd, 2);
        if (sfd > 2) close(sfd);
        close(master);
        /* initial size (24x80) */
        struct winsize ws; ws.ws_row = 24; ws.ws_col = 80; ws.ws_xpixel = 0; ws.ws_ypixel = 0;
        ioctl(1, TIOCSWINSZ, &ws);
        /* env for mosh-client */
        setenv("TERM", "xterm-256color", 1);
        if (ti) setenv("TERMINFO", ti, 1);
        if (key) setenv("MOSH_KEY", key, 1);
        setenv("MOSH_PREDICTION_DISPLAY", "adaptive", 1);
        execv(bin, args);
        _exit(127);
    }
    close(sfd);
    set_nonblock(master);
    g_master = master; g_pid = pid;
    (*env)->ReleaseStringUTFChars(env, binary, bin);
    (*env)->ReleaseStringUTFChars(env, terminfo, ti);
    (*env)->ReleaseStringUTFChars(env, moshKey, key);
    return (((jlong)pid) << 32) | (unsigned int)master;
}

JNIEXPORT jint JNICALL
Java_com_sshterm_mosh_MoshPty_nativeRead(JNIEnv *env, jclass clazz, jint fd, jbyteArray buf, jint off, jint len) {
    jbyte *p = (*env)->GetByteArrayElements(env, buf, 0);
    ssize_t r = read(fd, p + off, len);
    (*env)->ReleaseByteArrayElements(env, buf, p, 0);
    return (jint)r;
}

JNIEXPORT jint JNICALL
Java_com_sshterm_mosh_MoshPty_nativeWrite(JNIEnv *env, jclass clazz, jint fd, jbyteArray buf, jint off, jint len) {
    jbyte *p = (*env)->GetByteArrayElements(env, buf, 0);
    ssize_t w = write(fd, p + off, len);
    (*env)->ReleaseByteArrayElements(env, buf, p, 0);
    return (jint)w;
}

JNIEXPORT void JNICALL
Java_com_sshterm_mosh_MoshPty_nativeResize(JNIEnv *env, jclass clazz, jint fd, jint cols, jint rows) {
    struct winsize ws; ws.ws_row = (unsigned short)rows; ws.ws_col = (unsigned short)cols;
    ws.ws_xpixel = 0; ws.ws_ypixel = 0;
    ioctl(fd, TIOCSWINSZ, &ws);
}

JNIEXPORT void JNICALL
Java_com_sshterm_mosh_MoshPty_nativeClose(JNIEnv *env, jclass clazz, jint fd, jlong pid) {
    if (pid > 0) { kill(-(pid_t)pid, SIGTERM); }
    close(fd);
    if (pid > 0) { waitpid((pid_t)pid, NULL, WNOHANG); }
}
