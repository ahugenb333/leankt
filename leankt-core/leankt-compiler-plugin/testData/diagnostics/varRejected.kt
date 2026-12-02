// RUN_PIPELINE_TILL: FRONTEND

package example

import io.github.ahugenb333.leankt.Verified

@Verified
fun broken(x: Int): Int {
    <!LEANKT_ERROR("verified code cannot use 'var'")!>var y = x<!>
    return y
}
