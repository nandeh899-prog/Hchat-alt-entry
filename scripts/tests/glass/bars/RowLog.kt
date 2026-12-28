package com.aeonlab.toolkit.utils
object HLog { fun e(message:String,error:Throwable):Nothing = throw AssertionError(message,error) }
