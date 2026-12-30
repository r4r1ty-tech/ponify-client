package com.varuna.rustify.ui

import com.varuna.rustify.platform.AppDirs

/** Child-JVM probe: resolves AppDirs with isolated XDG/user.home and prints the paths. */
fun main() {
    println("data=${AppDirs.data.absolutePath}")
    println("config=${AppDirs.config.absolutePath}")
    println("state=${AppDirs.state.absolutePath}")
    println("cache=${AppDirs.cache.absolutePath}")
    println("database=${AppDirs.database.absolutePath}")
    println("tokenFile=${AppDirs.tokenFile.absolutePath}")
    println("configFile=${AppDirs.configFile.absolutePath}")
    println("syncLock=${AppDirs.syncLock.absolutePath}")
    println("appLog=${AppDirs.appLog.absolutePath}")
    println("dataName=${AppDirs.data.name}")
    println("configName=${AppDirs.config.name}")
    println("stateName=${AppDirs.state.name}")
    println("cacheName=${AppDirs.cache.name}")
}
