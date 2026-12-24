/*
 * Copyright (c) 2002-2026, City of Paris
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  1. Redistributions of source code must retain the above copyright notice
 *     and the following disclaimer.
 *
 *  2. Redistributions in binary form must reproduce the above copyright notice
 *     and the following disclaimer in the documentation and/or other materials
 *     provided with the distribution.
 *
 *  3. Neither the name of 'Mairie de Paris' nor 'Lutece' nor the names of its
 *     contributors may be used to endorse or promote products derived from
 *     this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * License 1.0
 */
package fr.paris.lutece.plugins.filegenerator.service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import fr.paris.lutece.plugins.filegenerator.business.TemporaryFile;
import fr.paris.lutece.plugins.filegenerator.business.TemporaryFileHome;
import fr.paris.lutece.portal.business.physicalfile.PhysicalFile;
import fr.paris.lutece.portal.business.user.AdminUser;
import fr.paris.lutece.test.LuteceTestCase;

/**
 * The generation runs in an asynchronous method without result: an exception thrown by the generator or by the storage must not escape (it
 * would be lost without any log), and the request of the file must end as failed (size -1) instead of staying "in progress" (size 0)
 */
public class TemporaryFileGenerationFailureTest extends LuteceTestCase
{
    private static final int SIZE_FAILED = -1;
    private AdminUser _user;

    /**
     * A file service that stores nothing: it gives the id of the physical file, or throws the given exception
     */
    private static final class StubTemporaryFileService extends TemporaryFileService
    {
        private final RuntimeException _exception;

        StubTemporaryFileService( RuntimeException exception )
        {
            _exception = exception;
        }

        @Override
        public String savePhysicalFile( TemporaryFile tempFile, PhysicalFile physicalFile )
        {
            if ( _exception != null )
            {
                throw _exception;
            }
            return "physical-36395";
        }
    }

    @BeforeEach
    protected void setUp( ) throws Exception
    {
        _user = new AdminUser( );
        _user.setUserId( 36395 );
        removeFilesOfUser( );
    }

    @AfterEach
    protected void tearDown( ) throws Exception
    {
        removeFilesOfUser( );
    }

    private void removeFilesOfUser( )
    {
        for ( TemporaryFile file : TemporaryFileHome.findByUser( _user ) )
        {
            TemporaryFileHome.remove( file.getIdFile( ) );
        }
    }

    private TemporaryFile runGeneration( IFileGenerator generator, TemporaryFileService service )
    {
        new TemporaryFileGeneratorService.GenerateFileRunnable( generator, _user, service ).run( );
        List<TemporaryFile> listFiles = TemporaryFileHome.findByUser( _user );
        assertEquals( 1, listFiles.size( ) );
        return TemporaryFileHome.findByPrimaryKey( listFiles.get( 0 ).getIdFile( ) );
    }

    /**
     * A generator that throws a runtime exception: the request ends as failed
     */
    @Test
    public void testGeneratorRuntimeExceptionMarksTheFileAsFailed( )
    {
        IFileGenerator generator = new MockFileGenerator( "a;b" )
        {
            @Override
            public Path generateFile( ) throws IOException
            {
                throw new IllegalStateException( "generator failure" );
            }
        };

        TemporaryFile file = runGeneration( generator, new StubTemporaryFileService( null ) );

        assertEquals( SIZE_FAILED, file.getSize( ) );
        assertNull( file.getIdPhysicalFile( ) );
    }

    /**
     * A storage that throws a runtime exception: the request ends as failed
     */
    @Test
    public void testStorageRuntimeExceptionMarksTheFileAsFailed( )
    {
        TemporaryFile file = runGeneration( new MockFileGenerator( "a;b" ), new StubTemporaryFileService( new IllegalStateException( "store failure" ) ) );

        assertEquals( SIZE_FAILED, file.getSize( ) );
        assertNull( file.getIdPhysicalFile( ) );
    }

    /**
     * A generation that succeeds: the request ends as generated, with its stored file
     */
    @Test
    public void testSuccessfulGenerationMarksTheFileAsGenerated( )
    {
        TemporaryFile file = runGeneration( new MockFileGenerator( "a;b" ), new StubTemporaryFileService( null ) );

        assertEquals( 3, file.getSize( ) );
        assertEquals( "physical-36395", file.getIdPhysicalFile( ) );
        assertEquals( "MockFile", file.getTitle( ) );
    }
}
