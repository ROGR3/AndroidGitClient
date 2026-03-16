package com.gitclient.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Persists the list of repo connections using SharedPreferences + Gson.
 */
class RepoStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("repos", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun getRepos(): List<RepoConnection> {
        val json = prefs.getString(KEY_REPOS, null) ?: return emptyList()
        val type = object : TypeToken<List<RepoConnection>>() {}.type
        return gson.fromJson(json, type)
    }

    fun saveRepo(repo: RepoConnection) {
        val list = getRepos().toMutableList()
        val index = list.indexOfFirst { it.id == repo.id }
        if (index >= 0) {
            list[index] = repo
        } else {
            list.add(repo)
        }
        persist(list)
    }

    fun deleteRepo(id: String) {
        val list = getRepos().filter { it.id != id }
        persist(list)
    }

    private fun persist(list: List<RepoConnection>) {
        prefs.edit().putString(KEY_REPOS, gson.toJson(list)).apply()
    }

    companion object {
        private const val KEY_REPOS = "repo_list"
    }
}
